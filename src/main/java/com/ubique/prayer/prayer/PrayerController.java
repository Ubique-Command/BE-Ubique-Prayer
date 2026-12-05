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
    @GetMapping
    public Data<Page<Post>> list(Authentication auth,
        @RequestParam(required=false) @Positive Long unitId,
        @RequestParam(defaultValue="") Set<String> categories,
        @RequestParam(required=false) Term term,
        @RequestParam(defaultValue="false") boolean onlyPrayed,
        @RequestParam(defaultValue="false") boolean mine,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return new Data<>(service.list(user(auth),unitId,categories,term,onlyPrayed,mine,page,size));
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
    @PostMapping("/{id}/hearts")
    @ResponseStatus(HttpStatus.CREATED)
    public Data<Heart> sendHeart(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody HeartRequest request) {
        return new Data<>(service.sendHeart(user(auth),id,request));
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
        if(auth==null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof PrayerPrincipal principal))
            throw new PrayerException(HttpStatus.UNAUTHORIZED,"AUTHENTICATION_REQUIRED","검증된 사용자 인증이 필요해요.");
        return principal.userId();
    }
}
