package com.ubique.prayer.prayer;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.ubique.prayer.prayer.PrayerDtos.*;

@Service
@Transactional(readOnly = true)
public class PrayerService {
    static final List<String> CATEGORIES = List.of("건강","가족","재정","진로·직장","관계","신앙","기타");
    static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private final PrayerRepository repository;
    private final Clock clock;
    private final Long intercessionUnitId;
    private final boolean clergySharedAccess;
    private final boolean historicalAccess;

    PrayerService(PrayerRepository repository, Clock clock,
        @Value("${prayer.intercession-unit-id:0}") long intercessionUnitId,
        @Value("${prayer.clergy-shared-access:true}") boolean clergySharedAccess,
        @Value("${prayer.historical-access:true}") boolean historicalAccess) {
        this.repository=repository;this.clock=clock;
        this.intercessionUnitId=intercessionUnitId>0?intercessionUnitId:null;
        this.clergySharedAccess=clergySharedAccess;this.historicalAccess=historicalAccess;
    }

    public Options options(long userId) {
        var viewer=repository.viewer(userId);
        var groups=repository.groups(userId);
        var visibilities=new ArrayList<>(List.of(Visibility.PRIVATE,Visibility.INTERCESSION));
        if (!groups.isEmpty()) visibilities.addAll(List.of(Visibility.UNIT_LEADERS,Visibility.UNIT_MEMBERS));
        return new Options(CATEGORIES,List.of(Term.values()),visibilities,groups,repository.activeIntercession(intercessionUnitId),repository.profile(viewer),repository.feedGroups(viewer));
    }

    public List<CellSummary> cells(long userId) {
        var viewer=repository.viewer(userId);
        var led=repository.ledCells(userId);
        if (!viewer.clergy() && led.isEmpty()) throw new PrayerException(HttpStatus.FORBIDDEN,"CELL_ACCESS_DENIED","셀 리더·부리더와 사역자만 볼 수 있어요.");
        LocalDate week=LocalDate.now(clock.withZone(KST)).with(java.time.DayOfWeek.MONDAY);
        return repository.cells(led,viewer.clergy(),week);
    }

    public List<CellMember> cellMembers(long userId, long unitId) {
        // Reuse the same server-side scope as the summary endpoint.
        if (cells(userId).stream().noneMatch(cell -> cell.id()==unitId)) throw PrayerException.notFound();
        return repository.cellMembers(unitId);
    }

    public Page<Post> list(long userId, Long unitId, Set<String> categories, Term term,
                           boolean prayed, boolean mine, int page, int size) {
        return list(userId,unitId,categories,term,prayed,mine,page,size,null,null,null);
    }
    public Page<Post> list(long userId, Long unitId, Set<String> categories, Term term,
                           boolean prayed, boolean mine, int page, int size,
                           FeedScope scope, GroupType groupType, PostStatus status) {
        validatePage(page,size);validateCategories(categories,false);
        var viewer=repository.viewer(userId);
        if (scope==FeedScope.INTERCESSION && !repository.profile(viewer).canViewIntercession())
            throw new PrayerException(HttpStatus.FORBIDDEN,"INTERCESSION_ACCESS_DENIED","중보기도팀과 사역자만 볼 수 있어요.");
        var selection=repository.list(viewer,clergySharedAccess,historicalAccess,unitId,categories,
            term==null?null:term.name(),prayed,mine,false,page,size,scope,groupType,status);
        return new Page<>(views(selection.posts(),viewer),selection.total(),page,size);
    }
    public AnswerNews answerNews(long userId) {
        var viewer=repository.viewer(userId);
        var selection=repository.list(viewer,clergySharedAccess,historicalAccess,null,Set.of(),null,true,false,true,0,5);
        return new AnswerNews(selection.total(),views(selection.posts(),viewer));
    }
    public Detail detail(long userId, long id) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,false);
        return new Detail(views(List.of(post),viewer).getFirst(),repository.updates(id));
    }

    @Transactional
    public Detail create(long userId, WriteRequest request) {
        var viewer=repository.viewer(userId);
        validateWrite(viewer,request);
        Instant now=clock.instant();
        var post=new PrayerPost();post.authorId=userId;post.createdAt=now;post.updatedAt=now;
        apply(post,request);
        repository.save(post);
        return new Detail(views(List.of(post),viewer).getFirst(),List.of());
    }
    @Transactional
    public Detail edit(long userId, long id, WriteRequest request) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,true);
        owner(viewer,post);
        if(request.version()==null || request.version()!=post.version)
            throw new PrayerException(HttpStatus.CONFLICT,"STALE_PRAYER","변경된 기도제목을 다시 불러와주세요.");
        validateWrite(viewer,request);
        if(expands(post,request) && !request.confirmAudienceExpansion())
            throw new PrayerException(HttpStatus.CONFLICT,"AUDIENCE_EXPANSION_CONFIRMATION_REQUIRED","공개 범위 확대를 확인해주세요.");
        apply(post,request);post.updatedAt=clock.instant();repository.flush();
        return new Detail(views(List.of(post),viewer).getFirst(),repository.updates(id));
    }
    @Transactional
    public PrayerResult pray(long userId, long id) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,true);
        if(post.authorId==userId) throw PrayerException.bad("내 기도제목에는 기도 반응을 남길 수 없어요.");
        Instant now=clock.instant();LocalDate day=now.atZone(KST).toLocalDate();
        boolean added=repository.pray(id,userId,day,now);
        var meta=repository.metadata(List.of(post),userId,day).get(id);
        return new PrayerResult(added,true,meta.prayers(),day);
    }
    @Transactional
    public Heart sendHeart(long userId, long id, HeartRequest request) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,true);
        if(post.authorId==userId) throw PrayerException.bad("내 기도제목에 받은 마음을 보낼 수 없어요.");
        return repository.addHeart(id,viewer,repository.senderGroup(viewer,post),request.message(),clock.instant());
    }
    public Page<Heart> hearts(long userId, long id, int page, int size) {
        validatePage(page,size);
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,false);owner(viewer,post);
        return new Page<>(repository.hearts(id,page,size),repository.heartCount(id),page,size);
    }
    @Transactional
    public Update addUpdate(long userId, long id, UpdateRequest request) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,true);owner(viewer,post);
        Instant now=clock.instant();
        if(request.type()==UpdateType.ANSWER) {
            post.status="ANSWERED";
            if(post.answeredAt==null) post.answeredAt=now;
        }
        post.updatedAt=now;
        var update=repository.addUpdate(id,request,now);repository.flush();return update;
    }

    private PrayerPost readable(PrayerRepository.Viewer viewer,long id,boolean lock) {
        var post=repository.find(id,lock);
        if(!repository.canView(id,viewer,clergySharedAccess,historicalAccess)) throw PrayerException.notFound();
        return post;
    }
    private void owner(PrayerRepository.Viewer viewer,PrayerPost post) {
        if(post.authorId!=viewer.id()) throw new PrayerException(HttpStatus.FORBIDDEN,"AUTHOR_ONLY","작성자만 이용할 수 있어요.");
    }
    private void validateWrite(PrayerRepository.Viewer viewer,WriteRequest r) {
        validateCategories(r.categories(),true);
        if(r.categories().contains("기타") && r.otherCategory().isBlank()) throw PrayerException.bad("기타 카테고리를 입력해주세요.");
        boolean grouped=r.visibility()==Visibility.UNIT_MEMBERS || r.visibility()==Visibility.UNIT_LEADERS;
        if(grouped) {
            repository.groups(viewer.id()).stream().filter(g -> Objects.equals(g.id(),r.targetUnitId())).findFirst()
                .orElseThrow(() -> PrayerException.bad("현재 소속된 활성 그룹을 선택해주세요."));
        } else if(r.targetUnitId()!=null) throw PrayerException.bad("이 공개 범위에서는 올릴 그룹을 선택하지 않아요.");
        if(r.visibility()==Visibility.INTERCESSION && !repository.activeIntercession(intercessionUnitId))
            throw new PrayerException(HttpStatus.CONFLICT,"INTERCESSION_NOT_CONFIGURED","수신 중보기도팀 설정이 필요해요.");
    }
    private void validateCategories(Set<String> categories,boolean required) {
        if(categories==null || (required && categories.isEmpty()) || categories.size()>7 || !CATEGORIES.containsAll(categories))
            throw PrayerException.bad("올바른 카테고리를 선택해주세요.");
    }
    private void validatePage(int page,int size) {
        if(page<0 || page>1000000 || size<1 || size>50) throw PrayerException.bad("page는 0~1000000, size는 1~50이어야 해요.");
    }
    private void apply(PrayerPost p,WriteRequest r) {
        p.title=r.title();p.content=r.body();p.categories.clear();p.categories.addAll(r.categories());
        p.otherCategory=r.categories().contains("기타")?r.otherCategory():"";
        p.term=r.term().name();p.visibility=r.visibility().name();p.targetUnitId=r.targetUnitId();
        p.intercessionUnitId=r.visibility()==Visibility.INTERCESSION?intercessionUnitId:null;
        p.endsOn=p.createdAt.atZone(KST).toLocalDate().plusDays(r.term().days);
    }
    private boolean expands(PrayerPost p,WriteRequest r) {
        if(r.visibility()==Visibility.PRIVATE) return false;
        if(p.visibility.equals("PRIVATE")) return true;
        if(p.visibility.equals(r.visibility().name())) return !Objects.equals(p.targetUnitId,r.targetUnitId())
            || (r.visibility()==Visibility.INTERCESSION && !Objects.equals(p.intercessionUnitId,intercessionUnitId));
        return !(p.visibility.equals("UNIT_MEMBERS") && r.visibility()==Visibility.UNIT_LEADERS && Objects.equals(p.targetUnitId,r.targetUnitId()));
    }
    private List<Post> views(List<PrayerPost> posts,PrayerRepository.Viewer viewer) {
        LocalDate today=clock.instant().atZone(KST).toLocalDate();
        var metadata=repository.metadata(posts,viewer.id(),today);
        return posts.stream().map(p -> {
            var m=metadata.get(p.id);boolean mine=p.authorId==viewer.id();
            return new Post(p.id,p.title,p.content,new LinkedHashSet<>(p.categories),p.otherCategory,p.term,p.visibility,
                p.targetUnitId,m.group(),p.status,new Author(p.authorId,m.authorName()),mine,p.createdAt,p.updatedAt,
                p.endsOn,ChronoUnit.DAYS.between(today,p.endsOn),m.prayers(),m.hasPrayed(),m.today(),
                mine || (viewer.clergy() && clergySharedAccess)?m.hearts():null,p.version);
        }).toList();
    }
}
