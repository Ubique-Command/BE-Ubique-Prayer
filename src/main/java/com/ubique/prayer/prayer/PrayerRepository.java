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
    record Metadata(String authorName, String group, long prayers, boolean hasPrayed, boolean today,
                    long hearts, long participants, boolean unread) {}

    // Constrain a group filter and its authority to the SAME audience row. A grant from
    // a team cannot reveal that the same prayer was shared with another cell's leaders.
    private static final String AUDIENCE = """
        SELECT 1 FROM prayer_audiences a JOIN community_units u ON u.unit_id=a.unit_id
        WHERE a.prayer_id=p.prayer_id AND u.status='ACTIVE'
          AND ((a.visibility='INTERCESSION' AND u.unit_type='INTERCESSION')
            OR (a.visibility IN ('UNIT_MEMBERS','UNIT_LEADERS') AND u.unit_type IN ('CELL','NEWCOMER','MINISTRY','TEAM')))
          AND (:clergy=true OR p.author_id=:viewer OR EXISTS (
            SELECT 1 FROM unit_memberships m
            WHERE m.unit_id=a.unit_id AND m.user_id=:viewer AND m.ended_at IS NULL
              AND m.joined_at<=CURRENT_TIMESTAMP AND (:history=true OR m.joined_at<=p.created_at)
              AND (a.visibility<>'UNIT_LEADERS' OR EXISTS (
                SELECT 1 FROM user_roles ur JOIN roles r ON r.role_id=ur.role_id
                WHERE ur.user_id=m.user_id AND ur.unit_id=a.unit_id AND ur.ended_at IS NULL
                  AND ur.assigned_at<=CURRENT_TIMESTAMP AND (:history=true OR ur.assigned_at<=p.created_at)
                  AND ((u.unit_type IN ('NEWCOMER','CELL') AND r.code IN ('CELL_LEADER','CELL_ASSISTANT'))
                    OR (u.unit_type IN ('MINISTRY','TEAM') AND r.code IN ('MINISTRY_LEADER','MINISTRY_ASSISTANT')))
              ))
          ))
        """;

    private static final String ACCESS = """
        p.deleted_at IS NULL AND (p.author_id=:viewer OR
        (p.visibility<>'PRIVATE' AND (:clergy=true OR EXISTS (
        """ + AUDIENCE + "))))";

    // A requester update is relevant only to previous intercessors. Encouragement
    // requires a different commenter who had prayed by the time they commented.
    private static final String UNREAD = """
        EXISTS (SELECT 1 FROM prayer_comments c
          WHERE c.prayer_id=p.prayer_id AND c.deleted_at IS NULL AND NOT c.is_anonymous
            AND c.author_id<>:viewer AND (p.author_id=:viewer OR c.author_id=p.author_id)
            AND c.comment_id>coalesce((SELECT x.through_id FROM prayer_comment_reads x
                WHERE x.prayer_id=p.prayer_id AND x.user_id=:viewer),0)
            AND EXISTS (SELECT 1 FROM prayer_reactions r WHERE r.prayer_id=p.prayer_id
                AND r.user_id=CASE WHEN p.author_id=:viewer THEN c.author_id ELSE :viewer END
                AND r.created_at<=c.created_at))
        """;

    Notices notices(Viewer viewer, boolean clergy, boolean history) {
        var row=rows("""
            SELECT coalesce(bool_or(p.author_id<>:viewer),false),coalesce(bool_or(p.author_id=:viewer),false)
            FROM prayer_posts p WHERE
            """ + ACCESS + " AND " + UNREAD, accessArgs(viewer,clergy,history)).getFirst();
        return new Notices((boolean)row[0],(boolean)row[1]);
    }

    private String categoryAndTerm(Map<String,Object> args, Set<String> categories, String term) {
        String where="";
        if (!categories.isEmpty()) {
            where+=" AND EXISTS (SELECT 1 FROM prayer_post_categories c WHERE c.prayer_id=p.prayer_id AND c.category IN (:categories))";
            args.put("categories",categories);
        }
        if (term!=null) { where+=" AND p.term=:term"; args.put("term",term); }
        return where;
    }

    // Return only the directory and visible totals. Fetch the selected person's posts on demand.
    List<Member> members(Viewer viewer, boolean clergy, boolean history, long unitId,
                         Set<String> categories, Term term) {
        var args=accessArgs(viewer,clergy,history);
        args.put("unit",unitId);
        String filters=categoryAndTerm(args,categories,term==null?null:term.name());
        String sql="""
            WITH current_members AS (
                SELECT v.user_id,v.name,v.name_suffix FROM users v
                JOIN unit_memberships m ON m.user_id=v.user_id
                WHERE v.status='ACTIVE' AND m.unit_id=:unit AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP
            ), visible_totals AS (
                SELECT p.author_id,count(*) AS total FROM prayer_posts p
                WHERE p.deleted_at IS NULL AND p.visibility<>'PRIVATE' AND EXISTS (
            """ + AUDIENCE + " AND a.unit_id=:unit AND a.visibility<>'INTERCESSION')" + filters + " " + """
                GROUP BY p.author_id
            )
            SELECT m.user_id,concat(m.name,m.name_suffix),coalesce(t.total,0)
            FROM current_members m LEFT JOIN visible_totals t ON t.author_id=m.user_id
            UNION ALL
            SELECT NULL,concat(r.user_name,r.user_name_suffix),0 FROM unit_memberships_roster r
            WHERE r.unit_id=:unit AND NOT EXISTS (
                SELECT 1 FROM users v WHERE v.name=r.user_name
                AND v.name_suffix IS NOT DISTINCT FROM r.user_name_suffix)
            ORDER BY 2,1
            """;
        return rows(sql,args).stream()
            .map(r -> new Member(r[0]==null?null:number(r[0]),(String)r[1],number(r[2]))).toList();
    }

    Viewer viewer(long id) {
        var rows = rows("""
            SELECT u.user_id,concat(u.name,u.name_suffix),r.code FROM users u JOIN roles r ON r.role_id=u.base_role_id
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
              AND u.status='ACTIVE' AND u.unit_type IN ('NEWCOMER','CELL','MINISTRY','TEAM')
              AND NOT (u.unit_type='TEAM' AND u.name='중보기도팀')
            ORDER BY CASE WHEN u.unit_type IN ('CELL','NEWCOMER') THEN 0 ELSE 1 END,m.joined_at,u.unit_id
            """, Map.of("id", userId)).stream()
            .map(r -> new Group(number(r[0]), (String) r[1], (String) r[2])).toList();
    }

    List<Group> feedGroups(Viewer viewer) {
        if (!viewer.clergy()) return groups(viewer.id());
        return rows("""
            SELECT unit_id,name,unit_type FROM community_units WHERE status='ACTIVE'
              AND unit_type IN ('CELL','NEWCOMER','MINISTRY','TEAM')
              AND NOT (unit_type='TEAM' AND name='중보기도팀')
            ORDER BY CASE WHEN unit_type IN ('MINISTRY','TEAM') THEN 1 ELSE 0 END,name,unit_id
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
              (SELECT count(*) FROM prayer_posts p WHERE EXISTS (SELECT 1 FROM prayer_audiences a WHERE a.prayer_id=p.prayer_id AND a.unit_id=u.unit_id) AND p.deleted_at IS NULL
                AND p.visibility<>'PRIVATE'),
              (SELECT count(*) FROM prayer_posts p WHERE EXISTS (SELECT 1 FROM prayer_audiences a WHERE a.prayer_id=p.prayer_id AND a.unit_id=u.unit_id) AND p.deleted_at IS NULL
                AND p.visibility<>'PRIVATE' AND EXISTS (
                  SELECT 1 FROM prayer_reactions r WHERE r.prayer_id=p.prayer_id AND r.prayed_on>=:week)),
              (SELECT count(*) FROM prayer_posts p WHERE EXISTS (SELECT 1 FROM prayer_audiences a WHERE a.prayer_id=p.prayer_id AND a.unit_id=u.unit_id) AND p.deleted_at IS NULL
                AND p.visibility<>'PRIVATE' AND p.status='ANSWERED')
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
              (SELECT count(*) FROM prayer_posts p WHERE p.author_id=v.user_id AND EXISTS (SELECT 1 FROM prayer_audiences a WHERE a.prayer_id=p.prayer_id AND a.unit_id=:unit)
                AND p.deleted_at IS NULL AND p.visibility<>'PRIVATE')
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
                   int page, int size, FeedScope scope, GroupType groupType, PostStatus status, Long authorId, LocalDate today) {
        var args = accessArgs(viewer, clergyEnabled, history);
        String where = " WHERE " + ACCESS;
        if (scope!=null || unitId!=null || groupType!=null) {
            where += " AND EXISTS (" + AUDIENCE;
            if (scope==FeedScope.INTERCESSION) where += " AND a.visibility='INTERCESSION'";
            if (scope==FeedScope.GROUP || scope==FeedScope.MEMBERS) where += " AND a.visibility<>'INTERCESSION'";
            if (groupType!=null) where += groupType==GroupType.CELL
                ? " AND u.unit_type IN ('CELL','NEWCOMER')" : " AND u.unit_type IN ('MINISTRY','TEAM')";
            if (unitId!=null) {
                where+=" AND a.unit_id=:unit";
                args.put("unit",unitId);
            }
            where+=")";
        }
        if (status!=null) { where+=" AND p.status=:postStatus"; args.put("postStatus",status.name()); }
        if (mine) where+=" AND p.author_id=:viewer";
        else where+=" AND p.visibility<>'PRIVATE'";
        if (!mine && !prayed && !answered && scope!=FeedScope.MEMBERS) {
            where+=" AND cast(p.created_at AT TIME ZONE 'Asia/Seoul' as date)<=:today AND p.ends_on>=:today";
            args.put("today",today);
        }
        if (scope==FeedScope.MEMBERS) {
            where+=" AND EXISTS (SELECT 1 FROM unit_memberships author_member JOIN users v ON v.user_id=author_member.user_id"
                + " WHERE author_member.unit_id=:unit AND v.user_id=p.author_id AND v.status='ACTIVE'"
                + " AND author_member.ended_at IS NULL AND author_member.joined_at<=CURRENT_TIMESTAMP)";
        }
        if (authorId!=null) {
            where+=" AND p.author_id=:author";
            args.put("author",authorId);
        }
        where+=categoryAndTerm(args,categories,term);
        if (prayed || answered) where+=" AND p.author_id<>:viewer AND EXISTS (SELECT 1 FROM prayer_reactions pr WHERE pr.prayer_id=p.prayer_id AND pr.user_id=:viewer)";
        if (answered) where+=" AND p.status='ANSWERED'";
        long total=count("SELECT count(*) FROM prayer_posts p"+where,args);
        String order=prayed
            ? " ORDER BY (SELECT max(pr.created_at) FROM prayer_reactions pr WHERE pr.prayer_id=p.prayer_id AND pr.user_id=:viewer) DESC,p.prayer_id DESC"
            : " ORDER BY p.created_at DESC,p.prayer_id DESC";
        Query q=bind(em.createNativeQuery("SELECT p.* FROM prayer_posts p"+where+order,PrayerPost.class),args);
        q.setFirstResult(Math.multiplyExact(page,size)); q.setMaxResults(size);
        @SuppressWarnings("unchecked") List<PrayerPost> posts=q.getResultList();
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
        String sql="""
            SELECT p.prayer_id,concat(u.name,u.name_suffix),
              coalesce((SELECT g.name FROM unit_memberships m JOIN community_units g ON g.unit_id=m.unit_id
                WHERE m.user_id=u.user_id AND m.ended_at IS NULL AND m.joined_at<=CURRENT_TIMESTAMP
                  AND g.unit_type IN ('CELL','NEWCOMER') AND g.status='ACTIVE' ORDER BY m.joined_at,g.unit_id LIMIT 1),
                CASE WHEN role.code='CLERGY' THEN '목회자' ELSE '' END),
              counts.total,counts.prayed,counts.today,
              (SELECT count(*) FROM prayer_hearts h WHERE h.prayer_id=p.prayer_id),
              counts.people,
            """ + UNREAD + """
            FROM prayer_posts p JOIN users u ON u.user_id=p.author_id JOIN roles role ON role.role_id=u.base_role_id
            CROSS JOIN LATERAL (
              SELECT count(*) total,count(DISTINCT user_id) people,
                coalesce(bool_or(user_id=:viewer),false) prayed,
                coalesce(bool_or(user_id=:viewer AND prayed_on=:today),false) today
              FROM prayer_reactions WHERE prayer_id=p.prayer_id
            ) counts WHERE p.prayer_id IN (:ids)
            """;
        for(var r:rows(sql, Map.of("viewer",viewer,"today",today,"ids",posts.stream().map(p -> p.id).toList())))
            result.put(number(r[0]),new Metadata((String)r[1],(String)r[2],number(r[3]),(Boolean)r[4],(Boolean)r[5],
                number(r[6]),number(r[7]),(Boolean)r[8]));
        return result;
    }

    Map<Long,List<Share>> shares(List<PrayerPost> posts) {
        Map<Long,List<Share>> result=new HashMap<>();
        if (posts.isEmpty()) return result;
        for (var post:posts) {
            var first=new Share(Visibility.valueOf(post.visibility),
                post.intercessionUnitId==null?post.targetUnitId:post.intercessionUnitId);
            result.put(post.id,new ArrayList<>(List.of(first)));
        }
        for (var r:rows("SELECT prayer_id,visibility,unit_id FROM prayer_additional_shares WHERE prayer_id IN (:ids) ORDER BY unit_id",
                Map.of("ids",posts.stream().map(p->p.id).toList())))
            result.get(number(r[0])).add(new Share(Visibility.valueOf((String)r[1]),number(r[2])));
        return result;
    }

    void replaceExtraShares(long id,List<Share> shares) {
        bind(em.createNativeQuery("DELETE FROM prayer_additional_shares WHERE prayer_id=:id"),Map.of("id",id)).executeUpdate();
        for (var share:shares.subList(1,shares.size()))
            bind(em.createNativeQuery("INSERT INTO prayer_additional_shares(prayer_id,unit_id,visibility) VALUES (:id,:unit,:visibility)"),
                Map.of("id",id,"unit",share.unitId(),"visibility",share.visibility().name())).executeUpdate();
    }

    List<Comment> comments(PrayerPost post) {
        return rows("""
            SELECT c.comment_id,c.author_id,concat(u.name,u.name_suffix),c.affiliation,c.content,c.created_at,c.is_anonymous
            FROM prayer_comments c JOIN users u ON u.user_id=c.author_id
            WHERE c.prayer_id=:id AND c.deleted_at IS NULL ORDER BY c.created_at,c.comment_id
            """,Map.of("id",post.id)).stream().map(r -> {
                boolean anonymous=(boolean)r[6];
                var author=anonymous?new Author(0,"익명"):new Author(number(r[1]),(String)r[2]);
                return new Comment(number(r[0]),author,anonymous?"":(String)r[3],(String)r[4],instant(r[5]),
                    !anonymous && post.authorId==author.id());
            }).toList();
    }

    Comment comment(PrayerPost post,Viewer viewer,CommentRequest request,Instant now) {
        String affiliation=viewer.clergy()?"목회자":groups(viewer.id()).stream().findFirst().map(Group::name).orElse("");
        var args=Map.of("id",post.id,"user",viewer.id(),"group",affiliation,
            "text",request.content().strip(),"now",now,"request",request.requestId());
        var row=rows("""
            INSERT INTO prayer_comments(prayer_id,author_id,affiliation,content,created_at,updated_at,request_id)
            VALUES (:id,:user,:group,:text,:now,:now,:request)
            ON CONFLICT (prayer_id,author_id,request_id) DO UPDATE SET request_id=excluded.request_id
            RETURNING comment_id,affiliation,content,created_at
            """,args).getFirst();
        return new Comment(number(row[0]),new Author(viewer.id(),viewer.name()),(String)row[1],(String)row[2],
            instant(row[3]),post.authorId==viewer.id());
    }

    void markRead(long viewer,long id,long through) {
        int changed=bind(em.createNativeQuery("""
            INSERT INTO prayer_comment_reads(user_id,prayer_id,through_id)
            SELECT :viewer,prayer_id,comment_id FROM prayer_comments
            WHERE prayer_id=:id AND comment_id=:through AND deleted_at IS NULL
            ON CONFLICT (user_id,prayer_id) DO UPDATE
              SET through_id=greatest(prayer_comment_reads.through_id,excluded.through_id)
            """),Map.of("viewer",viewer,"id",id,"through",through)).executeUpdate();
        if (changed==0) throw PrayerException.notFound();
    }

    void clearInteractions(long id, Instant now) {
        bind(em.createNativeQuery("UPDATE prayer_comments SET deleted_at=:now WHERE prayer_id=:id AND deleted_at IS NULL"),
            Map.of("id",id,"now",now)).executeUpdate();
        for (String table:List.of("prayer_reactions","prayer_comment_reads","prayer_additional_shares"))
            bind(em.createNativeQuery("DELETE FROM "+table+" WHERE prayer_id=:id"), Map.of("id",id)).executeUpdate();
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
