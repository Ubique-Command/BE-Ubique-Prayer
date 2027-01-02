package com.ubique.prayer.prayer;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.util.Set;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.validation.annotation.Validated;
import static com.ubique.prayer.prayer.PrayerDtos.*;

@RestController
@RequestMapping("/api/prayers")
@Validated
public class PrayerController {
    private final PrayerService service;
    PrayerController(PrayerService service) { this.service=service; }

    @GetMapping("/options")
    public Data<Options> options(Authentication auth) { return new Data<>(service.options(user(auth))); }
    @GetMapping("/cells")
    public Data<java.util.List<CellSummary>> cells(Authentication auth) { return new Data<>(service.cells(user(auth))); }
    @GetMapping("/cells/{unitId}/members")
    public Data<java.util.List<CellMember>> cellMembers(Authentication auth,@PathVariable @Positive long unitId) {
        return new Data<>(service.cellMembers(user(auth),unitId));
    }
    @GetMapping
    public Data<Page<Post>> list(Authentication auth,
        @RequestParam(required=false) @Positive Long unitId,
        @RequestParam(defaultValue="") Set<String> categories,
        @RequestParam(required=false) Term term,
        @RequestParam(defaultValue="false") boolean onlyPrayed,
        @RequestParam(defaultValue="false") boolean mine,
        @RequestParam(required=false) FeedScope scope,
        @RequestParam(required=false) GroupType groupType,
        @RequestParam(required=false) PostStatus status,
        @RequestParam(required=false) @Positive Long authorId,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return new Data<>(service.list(user(auth),unitId,categories,term,onlyPrayed,mine,page,size,scope,groupType,status,authorId));
    }
    @GetMapping("/answer-news")
    public Data<AnswerNews> answerNews(Authentication auth) { return new Data<>(service.answerNews(user(auth))); }
    @GetMapping("/{id}")
    public Data<Detail> detail(Authentication auth,@PathVariable @Positive long id) { return new Data<>(service.detail(user(auth),id)); }
    @PostMapping
    public ResponseEntity<Data<Detail>> create(Authentication auth,@Valid @RequestBody WriteRequest request) {
        var detail=service.create(user(auth),request);
        return ResponseEntity.created(URI.create("/api/prayers/"+detail.post().id())).body(new Data<>(detail));
    }
    @PutMapping("/{id}")
    public Data<Detail> edit(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody WriteRequest request) {
        return new Data<>(service.edit(user(auth),id,request));
    }
    @PostMapping("/{id}/prayers")
    public Data<PrayerResult> pray(Authentication auth,@PathVariable @Positive long id) { return new Data<>(service.pray(user(auth),id)); }
    @GetMapping("/groups/{unitId}/members")
    public Data<java.util.List<Member>> members(Authentication auth, @PathVariable @Positive long unitId,
            @RequestParam(defaultValue="") Set<String> categories, @RequestParam(required=false) Term term) {
        return new Data<>(service.members(user(auth),unitId,categories,term));
    }

    @GetMapping("/notices")
    public Data<Notices> notices(Authentication auth) {
        return new Data<>(service.notices(user(auth)));
    }

    @PostMapping("/{id}/comments")
    public Data<Comment> comment(Authentication auth, @PathVariable @Positive long id,
                                 @Valid @RequestBody CommentRequest request) {
        return new Data<>(service.comment(user(auth),id,request));
    }

    @PutMapping("/{id}/comments/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(Authentication auth, @PathVariable @Positive long id, @Valid @RequestBody ReadRequest request) {
        service.markRead(user(auth),id,request.throughId());
    }

    @PutMapping("/{id}/answer")
    public Data<Detail> answer(Authentication auth, @PathVariable @Positive long id, @Valid @RequestBody AnswerRequest request) {
        return new Data<>(service.answer(user(auth),id,request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication auth, @PathVariable @Positive long id,
                       @RequestParam @jakarta.validation.constraints.PositiveOrZero long version) {
        service.delete(user(auth),id,version);
    }

    // Never republish a private message submitted by an older client as a public comment.
    @PostMapping("/{id}/hearts")
    @ResponseStatus(HttpStatus.GONE)
    public void retiredHeart(Authentication auth, @PathVariable @Positive long id) {
        user(auth);
    }

    @GetMapping("/{id}/hearts")
    public Data<Page<Heart>> hearts(Authentication auth,@PathVariable @Positive long id,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return new Data<>(service.hearts(user(auth),id,page,size));
    }
    @PostMapping("/{id}/updates")
    @ResponseStatus(HttpStatus.CREATED)
    public Data<Update> update(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody UpdateRequest request) {
        return new Data<>(service.addUpdate(user(auth),id,request));
    }
    private long user(Authentication auth) {
        if (auth != null && auth.isAuthenticated()) {
            if (auth.getPrincipal() instanceof PrayerPrincipal principal && principal.userId() > 0)
                return principal.userId();
            // Consume the existing auth module's verified JWT; do not change its decoder or converter.
            if (auth instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken jwt) {
                try {
                    long id = Long.parseLong(jwt.getToken().getSubject());
                    if (id > 0 && jwt.getToken().getExpiresAt() != null) return id;
                } catch (NumberFormatException ignored) { }
            }
        }
        throw new PrayerException(HttpStatus.UNAUTHORIZED,"AUTHENTICATION_REQUIRED","검증된 사용자 인증이 필요해요.");
    }
}
