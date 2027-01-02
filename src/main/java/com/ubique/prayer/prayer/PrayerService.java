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
        var visibilities=new ArrayList<>(List.of(Visibility.PRIVATE,Visibility.CLERGY,Visibility.INTERCESSION));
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
        return list(userId,unitId,categories,term,prayed,mine,page,size,null,null,null,null);
    }
    public Page<Post> list(long userId, Long unitId, Set<String> categories, Term term,
                           boolean prayed, boolean mine, int page, int size,
                           FeedScope scope, GroupType groupType, PostStatus status, Long authorId) {
        validatePage(page,size);validateCategories(categories,false);
        var viewer=repository.viewer(userId);
        if (scope==FeedScope.INTERCESSION && !repository.profile(viewer).canViewIntercession())
            throw new PrayerException(HttpStatus.FORBIDDEN,"INTERCESSION_ACCESS_DENIED","중보기도팀과 사역자만 볼 수 있어요.");
        if (scope==FeedScope.MEMBERS) requireGroup(viewer,unitId);
        if (authorId!=null && scope!=FeedScope.MEMBERS)
            throw PrayerException.bad("구성원별 보기에서만 작성자를 선택할 수 있어요.");
        if (mine && prayed) throw PrayerException.bad("기도함 탭은 하나만 선택해주세요.");
        var selection=repository.list(viewer,clergySharedAccess,historicalAccess,unitId,categories,
            term==null?null:term.name(),prayed,mine,false,page,size,scope,groupType,status,authorId,clock.instant().atZone(KST).toLocalDate());
        return new Page<>(views(selection.posts(),viewer),selection.total(),page,size);
    }
    public AnswerNews answerNews(long userId) {
        var viewer=repository.viewer(userId);
        var selection=repository.list(viewer,clergySharedAccess,historicalAccess,null,Set.of(),null,true,false,true,0,5,null,null,null,null,clock.instant().atZone(KST).toLocalDate());
        return new AnswerNews(selection.total(),views(selection.posts(),viewer));
    }
    public Detail detail(long userId, long id) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,false);
        return detailOf(post,viewer);
    }

    @Transactional
    public Detail create(long userId, WriteRequest request) {
        var viewer=repository.viewer(userId);
        var shares=validateWrite(viewer,request,List.of());
        Instant now=clock.instant();
        var post=new PrayerPost();post.authorId=userId;post.createdAt=now;post.updatedAt=now;
        apply(post,request,shares.getFirst());
        repository.save(post);
        repository.replaceExtraShares(post.id,shares);
        return detailOf(post,viewer);
    }
    @Transactional
    public Detail edit(long userId, long id, WriteRequest request) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,true);
        owner(viewer,post);
        checkVersion(post,request.version());
        var previous=repository.shares(List.of(post)).get(id);
        var shares=validateWrite(viewer,request,previous);
        if(expands(previous,shares) && !request.confirmAudienceExpansion())
            throw new PrayerException(HttpStatus.CONFLICT,"AUDIENCE_EXPANSION_CONFIRMATION_REQUIRED","공개 범위 확대를 확인해주세요.");
        apply(post,request,shares.getFirst());
        post.updatedAt=clock.instant();
        repository.flush();
        repository.replaceExtraShares(id,shares);
        return detailOf(post,viewer);
    }

    public Notices notices(long userId) {
        return repository.notices(repository.viewer(userId),clergySharedAccess,historicalAccess);
    }

    private void requireGroup(PrayerRepository.Viewer viewer, Long unitId) {
        if (unitId==null || repository.feedGroups(viewer).stream().noneMatch(g->unitId.equals(g.id())))
            throw PrayerException.notFound();
    }

    public List<Member> members(long userId,long unitId,Set<String> categories,Term term) {
        var viewer=repository.viewer(userId);
        requireGroup(viewer,unitId);
        validateCategories(categories,false);
        return repository.members(viewer,clergySharedAccess,historicalAccess,unitId,categories,term);
    }

    @Transactional
    public Comment comment(long userId,long id,CommentRequest request) {
        var viewer=repository.viewer(userId);
        return repository.comment(readable(viewer,id,true),viewer,request,clock.instant());
    }

    @Transactional
    public void markRead(long userId,long id,long through) {
        readable(repository.viewer(userId),id,true);
        repository.markRead(userId,id,through);
    }

    private void checkVersion(PrayerPost post,Long version) {
        if(version==null || version!=post.version)
            throw new PrayerException(HttpStatus.CONFLICT,"STALE_PRAYER","변경된 기도제목을 다시 불러와주세요.");
    }

    @Transactional
    public Detail answer(long userId,long id,AnswerRequest request) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,true);
        owner(viewer,post);
        checkVersion(post,request.version());
        post.status=request.answered()?"ANSWERED":"OPEN";
        post.updatedAt=clock.instant();
        post.answeredAt=request.answered()?post.updatedAt:null;
        repository.flush();
        return detailOf(post,viewer);
    }

    @Transactional
    public void delete(long userId,long id,long version) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,true);
        owner(viewer,post);
        checkVersion(post,version);
        post.status="DELETED";
        post.deletedAt=post.updatedAt=clock.instant();
        repository.flush();
        repository.clearInteractions(id,post.deletedAt);
    }

    private Detail detailOf(PrayerPost post,PrayerRepository.Viewer viewer) {
        return new Detail(views(List.of(post),viewer).getFirst(),repository.updates(post.id),repository.comments(post));
    }

    @Transactional
    public PrayerResult pray(long userId, long id) {
        var viewer=repository.viewer(userId);
        var post=readable(viewer,id,true);
        Instant now=clock.instant();LocalDate day=now.atZone(KST).toLocalDate();
        boolean added=repository.pray(id,userId,day,now);
        var meta=repository.metadata(List.of(post),userId,day).get(id);
        return new PrayerResult(added,true,meta.prayers(),day,meta.participants());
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
        var update=repository.addUpdate(id,request,now);
        repository.comment(post,viewer,new CommentRequest(request.content(),UUID.randomUUID()),now);
        repository.flush();
        return update;
    }

    private PrayerPost readable(PrayerRepository.Viewer viewer,long id,boolean lock) {
        var post=repository.find(id,lock);
        if(!repository.canView(id,viewer,clergySharedAccess,historicalAccess)) throw PrayerException.notFound();
        return post;
    }
    private void owner(PrayerRepository.Viewer viewer,PrayerPost post) {
        if(post.authorId!=viewer.id()) throw new PrayerException(HttpStatus.FORBIDDEN,"AUTHOR_ONLY","작성자만 이용할 수 있어요.");
    }
    private List<Share> validateWrite(PrayerRepository.Viewer viewer, WriteRequest r, List<Share> previous) {
        validateCategories(r.categories(),true);
        if (r.categories().contains("기타") && r.otherCategory().isBlank())
            throw PrayerException.bad("기타 카테고리를 입력해주세요.");
        if ((r.shares()==null)==(r.visibility()==null) || (r.shares()!=null && r.targetUnitId()!=null))
            throw PrayerException.bad("공유 범위 형식을 확인해주세요.");
        var requested=r.shares()==null?List.of(new Share(r.visibility(),r.targetUnitId())):r.shares();
        List<Share> result=new ArrayList<>();
        var groups=repository.groups(viewer.id());
        boolean hasCell=false;
        Set<Long> seen=new HashSet<>();
        for (Share share:requested) {
            switch (share.visibility()) {
                case PRIVATE, CLERGY -> {
                    if(requested.size()!=1 || share.unitId()!=null)
                        throw PrayerException.bad("단독 공개 범위에 다른 대상을 추가할 수 없어요.");
                }
                case INTERCESSION -> {
                    if(share.unitId()!=null && !Objects.equals(share.unitId(),intercessionUnitId))
                        throw PrayerException.bad("중보기도팀을 다시 확인해주세요.");
                    if (!repository.activeIntercession(intercessionUnitId))
                        throw new PrayerException(HttpStatus.CONFLICT,"INTERCESSION_NOT_CONFIGURED","수신 중보기도팀 설정이 필요해요.");
                    share=new Share(Visibility.INTERCESSION,intercessionUnitId);
                }
                case UNIT_MEMBERS, UNIT_LEADERS -> {
                    Long unit=share.unitId();
                    var group=groups.stream().filter(g->Objects.equals(g.id(),unit)).findFirst()
                        .orElseThrow(()->PrayerException.bad("현재 소속된 활성 그룹을 선택해주세요."));
                    if (viewer.clergy() && !previous.contains(share))
                        throw PrayerException.bad("목회자는 셀과 사역팀을 선택할 수 없어요.");
                    if (Set.of("CELL","NEWCOMER").contains(group.type())) {
                        if (hasCell) throw PrayerException.bad("셀 공유 범위는 하나만 선택해주세요.");
                        hasCell=true;
                    } else if (share.visibility()==Visibility.UNIT_LEADERS && r.shares()!=null && !previous.contains(share)) {
                        throw PrayerException.bad("사역팀은 팀 전체에 공유할 수 있어요.");
                    }
                }
            }
            if (!seen.add(share.unitId())) throw PrayerException.bad("중복된 공유 대상이에요.");
            result.add(share);
        }
        return result;
    }

    private void validateCategories(Set<String> categories,boolean required) {
        if(categories==null || (required && categories.isEmpty()) || categories.size()>7 || !CATEGORIES.containsAll(categories))
            throw PrayerException.bad("올바른 카테고리를 선택해주세요.");
    }
    private void validatePage(int page,int size) {
        if(page<0 || page>1000000 || size<1 || size>50) throw PrayerException.bad("page는 0~1000000, size는 1~50이어야 해요.");
    }
    private void apply(PrayerPost p,WriteRequest r,Share primary) {
        p.title=r.title().strip();
        p.content=r.body().strip();
        p.categories.clear();
        p.categories.addAll(r.categories());
        p.otherCategory=r.categories().contains("기타")?r.otherCategory().strip():"";
        p.term=r.term().name();
        p.visibility=primary.visibility().name();
        boolean intercession=primary.visibility()==Visibility.INTERCESSION;
        p.targetUnitId=intercession?null:primary.unitId();
        p.intercessionUnitId=intercession?primary.unitId():null;
        p.endsOn=p.createdAt.atZone(KST).toLocalDate().plusDays(r.term().days-1L);
    }

    private boolean expands(List<Share> previous,List<Share> next) {
        if (next.getFirst().visibility()==Visibility.PRIVATE) return false;
        if (previous.getFirst().visibility()==Visibility.PRIVATE) return true;
        return next.stream().anyMatch(s -> s.visibility()!=Visibility.CLERGY && !previous.contains(s)
            && !(s.visibility()==Visibility.UNIT_LEADERS && previous.contains(new Share(Visibility.UNIT_MEMBERS,s.unitId()))));
    }

    private List<Post> views(List<PrayerPost> posts,PrayerRepository.Viewer viewer) {
        LocalDate today=clock.instant().atZone(KST).toLocalDate();
        var metadata=repository.metadata(posts,viewer.id(),today);
        var audiences=repository.shares(posts.stream().filter(p->p.authorId==viewer.id()).toList());
        return posts.stream().map(p -> {
            var m=metadata.get(p.id);boolean mine=p.authorId==viewer.id();
            return new Post(p.id,p.title,p.content,new LinkedHashSet<>(p.categories),p.otherCategory,p.term,mine?p.visibility:null,
                mine?p.targetUnitId:null,m.group(),p.status,new Author(p.authorId,m.authorName()),mine,p.createdAt,p.updatedAt,
                p.endsOn,ChronoUnit.DAYS.between(today,p.endsOn),m.prayers(),m.hasPrayed(),m.today(),
                mine?m.hearts():null,p.version,m.participants(),m.unread(),audiences.getOrDefault(p.id,List.of()));
        }).toList();
    }
}
