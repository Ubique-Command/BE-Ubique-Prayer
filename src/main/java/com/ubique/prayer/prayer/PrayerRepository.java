package com.ubique.prayer.prayer;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;
import static com.ubique.prayer.prayer.PrayerDtos.*;

@Repository
class PrayerRepository {
    @PersistenceContext private EntityManager em;

    record Viewer(long id, String name, boolean clergy) {}
    record Metadata(String authorName, String group, long prayers, boolean hasPrayed, boolean today, long hearts) {}

    // The same predicate gates list, detail, answer news and interactions before pagination.
    private static final String ACCESS = """
        p.deleted_at IS NULL AND (p.author_id = :viewer OR
        (p.visibility <> 'PRIVATE' AND (:clergy = true OR
          (p.visibility IN ('UNIT_MEMBERS','UNIT_LEADERS') AND EXISTS (
            SELECT 1 FROM community_units u JOIN unit_memberships m ON m.unit_id=u.unit_id
            WHERE u.unit_id=p.target_unit_id AND u.status='ACTIVE'
              AND u.unit_type IN ('NEWCOMER','CELL','MINISTRY')
              AND m.user_id=:viewer AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP
              AND (:history = true OR m.joined_at<=p.created_at)
              AND (p.visibility='UNIT_MEMBERS' OR EXISTS (
                SELECT 1 FROM user_roles ur JOIN roles r ON r.role_id=ur.role_id
                WHERE ur.user_id=:viewer AND ur.unit_id=u.unit_id AND ur.ended_at IS NULL
                  AND ur.assigned_at<=CURRENT_TIMESTAMP
                  AND (:history = true OR ur.assigned_at<=p.created_at)
                  AND ((u.unit_type IN ('NEWCOMER','CELL') AND r.code IN ('CELL_LEADER','CELL_ASSISTANT'))
                    OR (u.unit_type='MINISTRY' AND r.code IN ('MINISTRY_LEADER','MINISTRY_ASSISTANT'))))))) OR
          (p.visibility='INTERCESSION' AND EXISTS (
            SELECT 1 FROM community_units u JOIN unit_memberships m ON m.unit_id=u.unit_id
            WHERE u.unit_id=p.intercession_unit_id AND u.unit_type='INTERCESSION' AND u.status='ACTIVE'
              AND m.user_id=:viewer AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP
              AND (:history = true OR m.joined_at<=p.created_at))))))
        """;

    Viewer viewer(long id) {
        var rows = rows("""
            SELECT u.user_id,u.name,r.code FROM users u JOIN roles r ON r.role_id=u.base_role_id
            WHERE u.user_id=:id AND u.status='ACTIVE'
            """, Map.of("id", id));
        if (rows.isEmpty()) throw new PrayerException(org.springframework.http.HttpStatus.FORBIDDEN,
            "INACTIVE_USER", "활성 사용자만 이용할 수 있어요.");
        var row = rows.getFirst();
        return new Viewer(number(row[0]), (String) row[1], "CLERGY".equals(row[2]));
    }

    List<Group> groups(long userId) {
        return rows("""
            SELECT u.unit_id,u.name,u.unit_type FROM community_units u
            JOIN unit_memberships m ON m.unit_id=u.unit_id
            WHERE m.user_id=:id AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP
              AND u.status='ACTIVE' AND u.unit_type IN ('NEWCOMER','CELL','MINISTRY')
            ORDER BY CASE WHEN u.unit_type IN ('CELL','NEWCOMER') THEN 0 ELSE 1 END,m.joined_at,u.unit_id
            """, Map.of("id", userId)).stream()
            .map(r -> new Group(number(r[0]), (String) r[1], (String) r[2])).toList();
    }

    List<Group> feedGroups(Viewer viewer) {
        if (!viewer.clergy()) return groups(viewer.id());
        return rows("""
            SELECT unit_id,name,unit_type FROM community_units WHERE status='ACTIVE'
              AND unit_type IN ('CELL','NEWCOMER','MINISTRY')
            ORDER BY CASE WHEN unit_type='MINISTRY' THEN 1 ELSE 0 END,name,unit_id
            """,Map.of()).stream().map(r -> new Group(number(r[0]),(String)r[1],(String)r[2])).toList();
    }

    List<Long> ledCells(long userId) {
        return rows("""
            SELECT DISTINCT u.unit_id FROM community_units u
            JOIN unit_memberships m ON m.unit_id=u.unit_id AND m.user_id=:id
            JOIN user_roles ur ON ur.unit_id=u.unit_id AND ur.user_id=m.user_id
            JOIN roles r ON r.role_id=ur.role_id
            WHERE u.status='ACTIVE' AND u.unit_type IN ('CELL','NEWCOMER')
              AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP
              AND ur.ended_at IS NULL AND ur.assigned_at<=CURRENT_TIMESTAMP
              AND r.code IN ('CELL_LEADER','CELL_ASSISTANT')
            ORDER BY u.unit_id
            """,Map.of("id",userId)).stream().map(r -> number(r[0])).toList();
    }

    ViewerProfile profile(Viewer viewer) {
        boolean intercessor = count("""
            SELECT count(*) FROM unit_memberships m JOIN community_units u ON u.unit_id=m.unit_id
            WHERE m.user_id=:id AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP
              AND u.unit_type='INTERCESSION' AND u.status='ACTIVE'
            """,Map.of("id",viewer.id())) > 0;
        String role=viewer.clergy() ? "CLERGY" : !ledCells(viewer.id()).isEmpty() ? "CELL_LEADER" : intercessor ? "INTERCESSOR" : "MEMBER";
        return new ViewerProfile(viewer.id(),viewer.name(),role,viewer.clergy() || intercessor);
    }

    List<CellSummary> cells(List<Long> allowedIds, boolean allCells, LocalDate weekStart) {
        if (!allCells && allowedIds.isEmpty()) return List.of();
        String allowed=allCells ? "" : " AND u.unit_id IN (:ids)";
        var args=new HashMap<String,Object>();args.put("week",weekStart);
        if (!allCells) args.put("ids",allowedIds);
        return rows("""
            SELECT u.unit_id,u.name,
              (SELECT count(DISTINCT m.user_id) FROM unit_memberships m JOIN users v ON v.user_id=m.user_id
                WHERE m.unit_id=u.unit_id AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP AND v.status='ACTIVE'),
              (SELECT count(*) FROM prayer_posts p WHERE p.target_unit_id=u.unit_id AND p.deleted_at IS NULL
                AND p.visibility IN ('UNIT_MEMBERS','UNIT_LEADERS')),
              (SELECT count(*) FROM prayer_posts p WHERE p.target_unit_id=u.unit_id AND p.deleted_at IS NULL
                AND p.visibility IN ('UNIT_MEMBERS','UNIT_LEADERS') AND EXISTS (
                  SELECT 1 FROM prayer_reactions r WHERE r.prayer_id=p.prayer_id AND r.prayed_on>=:week)),
              (SELECT count(*) FROM prayer_posts p WHERE p.target_unit_id=u.unit_id AND p.deleted_at IS NULL
                AND p.visibility IN ('UNIT_MEMBERS','UNIT_LEADERS') AND p.status='ANSWERED')
            FROM community_units u WHERE u.status='ACTIVE' AND u.unit_type IN ('CELL','NEWCOMER')
            """+allowed+" ORDER BY u.name,u.unit_id",args).stream()
            .map(r -> new CellSummary(number(r[0]),(String)r[1],number(r[2]),number(r[3]),number(r[4]),number(r[5]))).toList();
    }

    List<CellMember> cellMembers(long unitId) {
        return rows("""
            SELECT v.user_id,v.name,
              coalesce((SELECT r.code FROM user_roles ur JOIN roles r ON r.role_id=ur.role_id
                WHERE ur.user_id=v.user_id AND ur.unit_id=:unit AND ur.ended_at IS NULL
                  AND ur.assigned_at<=CURRENT_TIMESTAMP AND r.code IN ('CELL_LEADER','CELL_ASSISTANT')
                ORDER BY r.code DESC LIMIT 1),'MEMBER'),
              (SELECT count(*) FROM prayer_posts p WHERE p.author_id=v.user_id AND p.target_unit_id=:unit
                AND p.deleted_at IS NULL AND p.visibility IN ('UNIT_MEMBERS','UNIT_LEADERS'))
            FROM users v WHERE v.status='ACTIVE' AND EXISTS (
                SELECT 1 FROM unit_memberships m WHERE m.user_id=v.user_id AND m.unit_id=:unit
                  AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP)
            ORDER BY v.name,v.user_id
            """,Map.of("unit",unitId)).stream()
            .map(r -> new CellMember(number(r[0]),(String)r[1],(String)r[2],number(r[3]))).toList();
    }

    boolean activeIntercession(Long id) {
        return id != null && count("SELECT count(*) FROM community_units WHERE unit_id=:id AND unit_type='INTERCESSION' AND status='ACTIVE'", Map.of("id",id)) == 1;
    }

    boolean canView(long id, Viewer viewer, boolean clergyEnabled, boolean history) {
        var args = accessArgs(viewer, clergyEnabled, history); args.put("id",id);
        return count("SELECT count(*) FROM prayer_posts p WHERE p.prayer_id=:id AND " + ACCESS,args) == 1;
    }

    record Selection(List<PrayerPost> posts, long total) {}
    Selection list(Viewer viewer, boolean clergyEnabled, boolean history, Long unitId,
                   Set<String> categories, String term, boolean prayed, boolean mine, boolean answered,
                   int page, int size) {
        return list(viewer,clergyEnabled,history,unitId,categories,term,prayed,mine,answered,page,size,null,null,null);
    }

    Selection list(Viewer viewer, boolean clergyEnabled, boolean history, Long unitId,
                   Set<String> categories, String term, boolean prayed, boolean mine, boolean answered,
                   int page, int size, FeedScope scope, GroupType groupType, PostStatus status) {
        var args = accessArgs(viewer, clergyEnabled, history);
        String where = " WHERE " + ACCESS;
        if (scope == FeedScope.INTERCESSION) where += " AND p.visibility='INTERCESSION'";
        if (scope == FeedScope.GROUP) where += " AND p.visibility IN ('UNIT_MEMBERS','UNIT_LEADERS')";
        if (groupType != null) {
            where += " AND EXISTS (SELECT 1 FROM community_units scope_unit WHERE scope_unit.unit_id=p.target_unit_id AND "
                + (groupType == GroupType.CELL ? "scope_unit.unit_type IN ('CELL','NEWCOMER')" : "scope_unit.unit_type='MINISTRY'") + ")";
        }
        if (status != null) { where += " AND p.status=:postStatus"; args.put("postStatus",status.name()); }
        if (mine) where += " AND p.author_id=:viewer";
        else where += " AND p.visibility<>'PRIVATE'";
        if (unitId != null) {
            where += " AND ((p.visibility IN ('UNIT_MEMBERS','UNIT_LEADERS') AND p.target_unit_id=:unit) OR (p.visibility='INTERCESSION' AND p.intercession_unit_id=:unit))";
            args.put("unit", unitId);
        }
        if (!categories.isEmpty()) {
            where += " AND EXISTS (SELECT 1 FROM prayer_post_categories c WHERE c.prayer_id=p.prayer_id AND c.category IN (:categories))";
            args.put("categories", categories);
        }
        if (term != null) { where += " AND p.term=:term"; args.put("term",term); }
        if (prayed || answered) where += " AND EXISTS (SELECT 1 FROM prayer_reactions pr WHERE pr.prayer_id=p.prayer_id AND pr.user_id=:viewer)";
        if (answered) where += " AND p.status='ANSWERED'";
        long total = count("SELECT count(*) FROM prayer_posts p" + where,args);
        String order = " ORDER BY CASE WHEN p.status='ANSWERED' THEN " + (prayed ? "0 ELSE 1" : "1 ELSE 0") + " END,p.created_at DESC,p.prayer_id DESC";
        Query q = bind(em.createNativeQuery("SELECT p.* FROM prayer_posts p" + where + order, PrayerPost.class),args);
        q.setFirstResult(Math.multiplyExact(page,size)); q.setMaxResults(size);
        @SuppressWarnings("unchecked") List<PrayerPost> posts = q.getResultList();
        return new Selection(posts,total);
    }

    PrayerPost find(long id, boolean lock) {
        PrayerPost p = lock ? em.find(PrayerPost.class,id,LockModeType.PESSIMISTIC_WRITE) : em.find(PrayerPost.class,id);
        if (p == null || p.deletedAt != null) throw PrayerException.notFound();
        return p;
    }
    void save(PrayerPost post) { em.persist(post); em.flush(); }
    void flush() { em.flush(); }

    Map<Long,Metadata> metadata(List<PrayerPost> posts, long viewer, LocalDate today) {
        if (posts.isEmpty()) return Map.of();
        var result = new HashMap<Long,Metadata>();
        for (var r : rows("""
            SELECT p.prayer_id,u.name,coalesce(g.name,''),
              (SELECT count(*) FROM prayer_reactions pr WHERE pr.prayer_id=p.prayer_id),
              EXISTS(SELECT 1 FROM prayer_reactions pr WHERE pr.prayer_id=p.prayer_id AND pr.user_id=:viewer),
              EXISTS(SELECT 1 FROM prayer_reactions pr WHERE pr.prayer_id=p.prayer_id AND pr.user_id=:viewer AND pr.prayed_on=:today),
              (SELECT count(*) FROM prayer_hearts h WHERE h.prayer_id=p.prayer_id)
            FROM prayer_posts p JOIN users u ON u.user_id=p.author_id
            LEFT JOIN community_units g ON g.unit_id=coalesce(p.target_unit_id,p.intercession_unit_id)
            WHERE p.prayer_id IN (:ids)
            """, Map.of("viewer",viewer,"today",today,"ids",posts.stream().map(p -> p.id).toList()))) {
            result.put(number(r[0]),new Metadata((String)r[1],(String)r[2],number(r[3]),(Boolean)r[4],(Boolean)r[5],number(r[6])));
        }
        return result;
    }
    boolean pray(long id, long viewer, LocalDate today, Instant now) {
        return bind(em.createNativeQuery("""
            INSERT INTO prayer_reactions(prayer_id,user_id,prayed_on,created_at)
            VALUES (:id,:viewer,:today,:now) ON CONFLICT DO NOTHING
            """), Map.of("id",id,"viewer",viewer,"today",today,"now",now)).executeUpdate() == 1;
    }
    List<Update> updates(long id) {
        return rows("SELECT update_id,update_type,content,created_at FROM prayer_updates WHERE prayer_id=:id ORDER BY created_at,update_id",Map.of("id",id))
            .stream().map(r -> new Update(number(r[0]),(String)r[1],(String)r[2],instant(r[3]))).toList();
    }
    Update addUpdate(long id, UpdateRequest request, Instant now) {
        Number key = (Number)bind(em.createNativeQuery("INSERT INTO prayer_updates(prayer_id,update_type,content,created_at) VALUES (:id,:type,:text,:now) RETURNING update_id"),
            Map.of("id",id,"type",request.type().name(),"text",request.content(),"now",now)).getSingleResult();
        return new Update(key.longValue(),request.type().name(),request.content(),now);
    }
    String senderGroup(Viewer viewer, PrayerPost post) {
        var shared = rows("""
            SELECT u.name FROM community_units u
            JOIN unit_memberships sender ON sender.unit_id=u.unit_id
            JOIN unit_memberships author ON author.unit_id=u.unit_id
            WHERE sender.user_id=:viewer AND author.user_id=:author
              AND sender.ended_at IS NULL AND author.ended_at IS NULL
              AND sender.joined_at<=CURRENT_TIMESTAMP AND author.joined_at<=CURRENT_TIMESTAMP
              AND u.status='ACTIVE' AND u.unit_type IN ('CELL','NEWCOMER','MINISTRY')
            ORDER BY CASE WHEN u.unit_type IN ('CELL','NEWCOMER') THEN 0 ELSE 1 END,sender.joined_at,u.unit_id
            LIMIT 1
            """,Map.of("viewer",viewer.id(),"author",post.authorId));
        if (!shared.isEmpty()) return (String)shared.getFirst()[0];
        if (viewer.clergy()) return "사역자";
        boolean intercessor = count("""
            SELECT count(*) FROM unit_memberships m JOIN community_units u ON u.unit_id=m.unit_id
            WHERE m.user_id=:viewer AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP
              AND u.status='ACTIVE' AND u.unit_type='INTERCESSION'
            """, Map.of("viewer",viewer.id())) > 0;
        return intercessor ? "중보기도팀" : "소속 그룹 없음";
    }
    Heart addHeart(long id, Viewer viewer, String group, String message, Instant now) {
        Number key = (Number)bind(em.createNativeQuery("INSERT INTO prayer_hearts(prayer_id,sender_id,sender_group,message,created_at) VALUES (:id,:viewer,:group,:message,:now) RETURNING heart_id"),
            Map.of("id",id,"viewer",viewer.id(),"group",group,"message",message,"now",now)).getSingleResult();
        return new Heart(key.longValue(),new Author(viewer.id(),viewer.name()),group,message,now);
    }
    long heartCount(long id) { return count("SELECT count(*) FROM prayer_hearts WHERE prayer_id=:id",Map.of("id",id)); }
    List<Heart> hearts(long id, int page, int size) {
        Query q = bind(em.createNativeQuery("""
            SELECT h.heart_id,u.user_id,u.name,h.sender_group,h.message,h.created_at
            FROM prayer_hearts h JOIN users u ON u.user_id=h.sender_id
            WHERE h.prayer_id=:id ORDER BY h.created_at DESC,h.heart_id DESC
            """),Map.of("id",id));
        q.setFirstResult(Math.multiplyExact(page,size)); q.setMaxResults(size);
        @SuppressWarnings("unchecked") List<Object[]> rows = q.getResultList();
        return rows.stream().map(r -> new Heart(number(r[0]),new Author(number(r[1]),(String)r[2]),(String)r[3],(String)r[4],instant(r[5]))).toList();
    }

    private Map<String,Object> accessArgs(Viewer viewer, boolean clergyEnabled, boolean history) {
        var args = new HashMap<String,Object>();
        args.put("viewer",viewer.id());args.put("clergy",viewer.clergy() && clergyEnabled);args.put("history",history);
        return args;
    }
    private Query bind(Query q, Map<String,?> args) { args.forEach(q::setParameter); return q; }
    private long count(String sql, Map<String,?> args) { return ((Number)bind(em.createNativeQuery(sql),args).getSingleResult()).longValue(); }
    @SuppressWarnings("unchecked")
    private List<Object[]> rows(String sql, Map<String,?> args) {
        List<?> result = bind(em.createNativeQuery(sql),args).getResultList();
        return result.stream().map(r -> r instanceof Object[] a ? a : new Object[]{r}).toList();
    }
    private static long number(Object value) { return ((Number)value).longValue(); }
    private static Instant instant(Object value) {
        if (value instanceof Instant i) return i;
        if (value instanceof OffsetDateTime o) return o.toInstant();
        return ((java.sql.Timestamp)value).toInstant();
    }
}
