package com.ubique.prayer;

import com.ubique.prayer.prayer.*;
import com.ubique.prayer.config.ServiceJwtConfig;
import java.security.*;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.config.import=","spring.datasource.url=","spring.datasource.username=",
    "spring.datasource.password=","prayer.intercession-unit-id=30","prayer.cors.allowed-origins=http://localhost:3000"})
@AutoConfigureMockMvc
@Import({PostgresTestConfiguration.class,PrayerApiTests.TestTime.class})
class PrayerApiTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PrayerService service;
    @Autowired MutableClock clock;
    @Autowired PostgreSQLContainer postgres;
    static final KeyPair TOKEN_KEYS=keys();
    static KeyPair keys() {
        try { var generator=KeyPairGenerator.getInstance("RSA");generator.initialize(2048);return generator.generateKeyPair(); }
        catch(Exception e) { throw new IllegalStateException(e); }
    }
    static String token(KeyPair keys,String issuer,String audience,String subject,Long expires) throws Exception {
        var b64=Base64.getUrlEncoder().withoutPadding();
        String header=b64.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String claims="{\"iss\":\""+issuer+"\",\"sub\":\""+subject+"\""
            +(audience==null?"":",\"aud\":[\""+audience+"\"]")
            +(expires==null?"":",\"exp\":"+expires)+"}";
        String payload=b64.encodeToString(claims.getBytes(StandardCharsets.UTF_8));
        String content=header+"."+payload;
        var signature=Signature.getInstance("SHA256withRSA");signature.initSign(keys.getPrivate());
        signature.update(content.getBytes(StandardCharsets.US_ASCII));
        return content+"."+b64.encodeToString(signature.sign());
    }
    static class MutableClock extends Clock {
        final AtomicReference<Instant> time=new AtomicReference<>();
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return this;}
        public Instant instant(){return time.get();}
    }
    @TestConfiguration(proxyBeanMethods=false)
    static class TestTime {
        @Bean @Primary MutableClock testClock(){return new MutableClock();}
        @Bean JwtDecoder testJwtDecoder() throws Exception {
            String pem="-----BEGIN PUBLIC KEY-----\n"+Base64.getEncoder().encodeToString(TOKEN_KEYS.getPublic().getEncoded())+"\n-----END PUBLIC KEY-----";
            return new ServiceJwtConfig().serviceJwtDecoder(new ByteArrayResource(pem.getBytes(StandardCharsets.US_ASCII)),"https://issuer.example.com","prayer-api");
        }
    }
    static RequestPostProcessor as(long id) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(new PrayerPrincipal(id),null,List.of()));
    }
    @BeforeEach
    void seed() {
        clock.time.set(Instant.parse("2026-12-05T14:59:59Z"));
        jdbc.execute("""
            TRUNCATE prayer_updates,prayer_hearts,prayer_post_categories,prayer_reactions,prayer_comments,
            prayer_posts,user_roles,unit_memberships,clergy_profiles,social_accounts,refresh_tokens,users,community_units RESTART IDENTITY
            """);
        for(long id=1;id<=7;id++) jdbc.update("""
            INSERT INTO users(user_id,name,email,birth,base_role_id,status)
            SELECT ?,?, ?,DATE '2000-01-01',role_id,'ACTIVE' FROM roles WHERE code=?
            """,id,"user"+id,"user"+id+"@example.com",id==4?"CLERGY":"LAY");
        jdbc.execute("""
            INSERT INTO community_units(unit_id,unit_type,name,cell_category,status) VALUES
            (10,'CELL','셀 A','A','ACTIVE'),(20,'MINISTRY','팀 A',NULL,'ACTIVE'),
            (30,'INTERCESSION','중보팀',NULL,'ACTIVE'),(40,'CELL','셀 B','B','ACTIVE');
            INSERT INTO unit_memberships(unit_id,user_id,joined_at) VALUES
            (10,1,'2020-01-01'),(20,1,'2020-01-02'),(10,2,'2020-01-01'),(20,2,'2020-01-02'),
            (10,3,'2020-01-01'),(30,5,'2020-01-01'),(40,6,'2020-01-01');
            INSERT INTO user_roles(user_id,role_id,unit_id,assigned_at)
            SELECT 3,role_id,10,TIMESTAMPTZ '2020-01-01' FROM roles WHERE code='CELL_ASSISTANT';
            """);
    }
    String body(String visibility,Long group,Long version,boolean confirm) {
        return """
            {"title":"함께 기도","body":"기도 내용","categories":["건강","가족"],"otherCategory":"",
            "term":"SHORT","visibility":"%s","targetUnitId":%s,"version":%s,"confirmAudienceExpansion":%s}
            """.formatted(visibility,group,version,confirm);
    }
    long create(String visibility,Long group) throws Exception {
        mvc.perform(post("/api/prayers").with(as(1)).with(csrf()).contentType("application/json").content(body(visibility,group,null,false)))
            .andExpect(status().isCreated()).andExpect(header().exists("Location"));
        return jdbc.queryForObject("SELECT max(prayer_id) FROM prayer_posts",Long.class);
    }
    @Test void authenticationCannotBeSuppliedAsAUserIdHeaderOrName() throws Exception {
        mvc.perform(get("/api/prayers").header("X-User-Id","1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/prayers").with(user("1"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/prayers").with(as(1)).contentType("application/json").content(body("PRIVATE",null,null,false)))
            .andExpect(status().isForbidden());
        jdbc.update("UPDATE users SET status='INACTIVE' WHERE user_id=1");
        mvc.perform(get("/api/prayers/options").with(as(1))).andExpect(status().isForbidden());
    }
    @Test void createReadEditFiltersAndPaginationUseSavedFields() throws Exception {
        long id=create("UNIT_MEMBERS",10L);
        mvc.perform(get("/api/prayers/"+id).with(as(2)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.post.categories.length()").value(2))
            .andExpect(jsonPath("$.data.post.endsOn").value("2027-02-03"))
            .andExpect(jsonPath("$.data.post.heartCount").isEmpty());
        mvc.perform(get("/api/prayers").with(as(2)).param("categories","건강,재정").param("unitId","10").param("size","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(get("/api/prayers").with(as(2)).param("categories","재정"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(put("/api/prayers/"+id).with(as(1)).with(csrf()).contentType("application/json").content(body("PRIVATE",null,0L,false)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.post.version").value(1));
        mvc.perform(put("/api/prayers/"+id).with(as(1)).with(csrf()).contentType("application/json").content(body("UNIT_MEMBERS",10L,1L,false)))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("AUDIENCE_EXPANSION_CONFIRMATION_REQUIRED"));
        mvc.perform(put("/api/prayers/"+id).with(as(1)).with(csrf()).contentType("application/json").content(body("UNIT_MEMBERS",10L,1L,true)))
            .andExpect(status().isOk());
        mvc.perform(put("/api/prayers/"+id).with(as(1)).with(csrf()).contentType("application/json").content(body("PRIVATE",null,1L,false)))
            .andExpect(status().isConflict());
    }
    @Test void visibilityMatrixAndInteractionsNeverLeakPrivateOrIntercessionPosts() throws Exception {
        long privateId=create("PRIVATE",null);
        long leaders=create("UNIT_LEADERS",10L);
        long members=create("UNIT_MEMBERS",10L);
        long intercession=create("INTERCESSION",null);
        for(long viewer:List.of(2L,3L,4L,5L,6L))
            mvc.perform(get("/api/prayers/"+privateId).with(as(viewer))).andExpect(status().isNotFound());
        for(long viewer:List.of(3L,4L)) mvc.perform(get("/api/prayers/"+leaders).with(as(viewer))).andExpect(status().isOk());
        for(long viewer:List.of(2L,5L,6L)) mvc.perform(get("/api/prayers/"+leaders).with(as(viewer))).andExpect(status().isNotFound());
        for(long viewer:List.of(2L,3L,4L)) mvc.perform(get("/api/prayers/"+members).with(as(viewer))).andExpect(status().isOk());
        for(long viewer:List.of(4L,5L)) mvc.perform(get("/api/prayers/"+intercession).with(as(viewer))).andExpect(status().isOk());
        for(long viewer:List.of(2L,3L,6L)) {
            mvc.perform(get("/api/prayers/"+intercession).with(as(viewer))).andExpect(status().isNotFound());
            mvc.perform(post("/api/prayers/"+intercession+"/prayers").with(as(viewer)).with(csrf())).andExpect(status().isNotFound());
            mvc.perform(post("/api/prayers/"+intercession+"/hearts").with(as(viewer)).with(csrf()).contentType("application/json").content("{\"message\":\"마음\"}"))
                .andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/prayers").with(as(6)).param("size","1")).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/prayers").with(as(1)).param("mine","true")).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(4));
        mvc.perform(get("/api/prayers").with(as(1))).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(3));
    }
    @Test void membershipAndLeadershipChangesAreAppliedToExistingPosts() throws Exception {
        long id=create("UNIT_MEMBERS",10L);
        // Current membership explicitly grants access to older posts.
        jdbc.update("INSERT INTO unit_memberships(unit_id,user_id,joined_at) VALUES (10,7,CURRENT_TIMESTAMP)");
        mvc.perform(get("/api/prayers/"+id).with(as(7))).andExpect(status().isOk());
        jdbc.update("UPDATE unit_memberships SET ended_at=CURRENT_TIMESTAMP WHERE user_id=2");
        mvc.perform(get("/api/prayers/"+id).with(as(2))).andExpect(status().isNotFound());
        jdbc.update("UPDATE community_units SET status='INACTIVE' WHERE unit_id=10");
        mvc.perform(get("/api/prayers/"+id).with(as(3))).andExpect(status().isNotFound());
        mvc.perform(get("/api/prayers/"+id).with(as(1))).andExpect(status().isOk());
    }
    @Test void heartsAreVisibleOnlyToAuthorAndSenderGroupComesFromServer() throws Exception {
        long id=create("UNIT_MEMBERS",10L);
        mvc.perform(post("/api/prayers/"+id+"/hearts").with(as(2)).with(csrf()).contentType("application/json").content("{\"message\":\"함께 기도해요\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.sender.name").value("user2"))
            .andExpect(jsonPath("$.data.group").value("셀 A"));
        for(long viewer:List.of(2L,3L,4L)) mvc.perform(get("/api/prayers/"+id+"/hearts").with(as(viewer))).andExpect(status().isForbidden());
        mvc.perform(get("/api/prayers/"+id+"/hearts").with(as(1)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(put("/api/prayers/"+id).with(as(2)).with(csrf()).contentType("application/json").content(body("PRIVATE",null,0L,false)))
            .andExpect(status().isForbidden());
    }
    @Test void dailyPrayerIsIdempotentAndResetsAtKstMidnightWithoutLosingHistory() throws Exception {
        long id=create("UNIT_MEMBERS",10L);
        for(int n=0;n<2;n++) mvc.perform(post("/api/prayers/"+id+"/prayers").with(as(2)).with(csrf()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.added").value(n==0)).andExpect(jsonPath("$.data.prayerCount").value(1));
        clock.time.set(Instant.parse("2026-12-05T15:00:00Z"));
        mvc.perform(get("/api/prayers/"+id).with(as(2))).andExpect(jsonPath("$.data.post.prayedToday").value(false));
        mvc.perform(post("/api/prayers/"+id+"/prayers").with(as(2)).with(csrf()))
            .andExpect(jsonPath("$.data.prayerCount").value(2)).andExpect(jsonPath("$.data.prayedOn").value("2026-12-06"));
        mvc.perform(post("/api/prayers/"+id+"/prayers").with(as(1)).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/prayers/"+id+"/prayers").with(as(2)).with(csrf())).andExpect(status().isMethodNotAllowed());
    }
    @Test void concurrentPrayerRequestsCountOnlyOnce() throws Exception {
        long id=create("UNIT_MEMBERS",10L);
        try(var pool=Executors.newFixedThreadPool(4)) {
            var tasks=new ArrayList<Callable<Boolean>>();
            for(int i=0;i<8;i++) tasks.add(() -> service.pray(2,id).added());
            int added=0;
            for(var future:pool.invokeAll(tasks)) if(future.get()) added++;
            assertThat(added).isEqualTo(1);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM prayer_reactions WHERE prayer_id=?",Long.class,id)).isEqualTo(1);
    }
    @Test void answerNewsRequiresPrayerHistoryAndCurrentReadPermission() throws Exception {
        long id=create("UNIT_MEMBERS",10L);
        service.pray(2,id);
        mvc.perform(post("/api/prayers/"+id+"/updates").with(as(1)).with(csrf()).contentType("application/json").content("{\"type\":\"ANSWER\",\"content\":\"감사합니다\"}"))
            .andExpect(status().isCreated());
        mvc.perform(get("/api/prayers/answer-news").with(as(2))).andExpect(jsonPath("$.data.count").value(1));
        mvc.perform(get("/api/prayers/answer-news").with(as(3))).andExpect(jsonPath("$.data.count").value(0));
        jdbc.update("UPDATE unit_memberships SET ended_at=CURRENT_TIMESTAMP WHERE user_id=2");
        mvc.perform(get("/api/prayers/answer-news").with(as(2))).andExpect(jsonPath("$.data.count").value(0));
    }
    @Test void validationRejectsInvalidScopeAndInputsAndUnconfiguredTeam() throws Exception {
        mvc.perform(post("/api/prayers").with(as(1)).with(csrf()).contentType("application/json").content(body("UNIT_MEMBERS",40L,null,false)))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/prayers").with(as(1)).with(csrf()).contentType("application/json").content(body("PRIVATE",10L,null,false)))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/prayers").with(as(1)).with(csrf()).contentType("application/json").content(body("PRIVATE",null,null,false).replace("함께 기도"," ")))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/prayers").with(as(1)).with(csrf()).contentType("application/json").content(body("PRIVATE",null,null,false).replace("건강","기타")))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/prayers").with(as(1)).param("size","51")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/prayers").with(as(1)).param("categories","unknown")).andExpect(status().isBadRequest());
        jdbc.update("UPDATE community_units SET status='INACTIVE' WHERE unit_id=30");
        mvc.perform(post("/api/prayers").with(as(1)).with(csrf()).contentType("application/json").content(body("INTERCESSION",null,null,false)))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("INTERCESSION_NOT_CONFIGURED"));
    }
    @Test void realBearerTokensRequireTrustedSignatureAndServiceClaims() throws Exception {
        long expires=Instant.now().plusSeconds(600).getEpochSecond();
        String valid=token(TOKEN_KEYS,"https://issuer.example.com","prayer-api","1",expires);
        mvc.perform(get("/api/prayers/options").header("Authorization","Bearer "+valid))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.groups[0].id").value(10));
        // A verified Bearer request works without disabling CSRF globally.
        mvc.perform(post("/api/prayers").header("Authorization","Bearer "+valid).contentType("application/json").content(body("PRIVATE",null,null,false)))
            .andExpect(status().isCreated());
        for(String invalid:List.of(
            token(keys(),"https://issuer.example.com","prayer-api","1",expires),
            token(TOKEN_KEYS,"https://issuer.example.com",null,"1",expires),
            token(TOKEN_KEYS,"https://issuer.example.com","prayer-api","1",null),
            token(TOKEN_KEYS,"https://wrong.example.com","prayer-api","1",expires),
            token(TOKEN_KEYS,"https://issuer.example.com","wrong-api","1",expires),
            token(TOKEN_KEYS,"https://issuer.example.com","prayer-api","not-a-user",expires),
            token(TOKEN_KEYS,"https://issuer.example.com","prayer-api","1",Instant.now().minusSeconds(120).getEpochSecond()))) {
            mvc.perform(get("/api/prayers/options").header("Authorization","Bearer "+invalid)).andExpect(status().isUnauthorized());
        }
    }
    @Test void v2UpgradePreservesExistingPostAndKstReactionHistory() {
        var datasource=new DriverManagerDataSource(postgres.getJdbcUrl(),postgres.getUsername(),postgres.getPassword());
        var properties=new Properties();properties.setProperty("currentSchema","upgrade_test");
        datasource.setConnectionProperties(properties);
        var old=Flyway.configure().dataSource(datasource).defaultSchema("upgrade_test").schemas("upgrade_test").target("1").load();
        old.migrate();
        var oldJdbc=new JdbcTemplate(datasource);
        oldJdbc.execute("""
            INSERT INTO users(user_id,name,email,birth,base_role_id,status)
            SELECT 1,'legacy','legacy@example.com',DATE '2000-01-01',role_id,'ACTIVE' FROM roles WHERE code='LAY';
            INSERT INTO prayer_posts(prayer_id,author_id,title,content,visibility,created_at)
            VALUES (1,1,'legacy title','legacy content','PRIVATE',TIMESTAMPTZ '2026-12-05 16:00:00+00');
            INSERT INTO prayer_reactions(prayer_id,user_id,created_at)
            VALUES (1,1,TIMESTAMPTZ '2026-12-05 16:00:00+00');
            """);
        Flyway.configure().dataSource(datasource).defaultSchema("upgrade_test").schemas("upgrade_test").load().migrate();
        assertThat(oldJdbc.queryForObject("SELECT title FROM prayer_posts WHERE prayer_id=1",String.class)).isEqualTo("legacy title");
        assertThat(oldJdbc.queryForObject("SELECT ends_on FROM prayer_posts WHERE prayer_id=1",java.time.LocalDate.class)).isEqualTo(LocalDate.of(2027,2,4));
        assertThat(oldJdbc.queryForObject("SELECT prayed_on FROM prayer_reactions WHERE prayer_id=1",java.time.LocalDate.class)).isEqualTo(LocalDate.of(2026,12,6));
        assertThat(oldJdbc.queryForObject("SELECT count(*) FROM prayer_post_categories",Long.class)).isZero();
        // A later KST day can be inserted without replacing the migrated record.
        oldJdbc.execute("INSERT INTO prayer_reactions(prayer_id,user_id,prayed_on) VALUES (1,1,DATE '2026-12-07')");
        assertThat(oldJdbc.queryForObject("SELECT count(*) FROM prayer_reactions",Long.class)).isEqualTo(2);
    }

    @Test void ministryLeadersAndAssistantsHaveOnlyTheirOwnTeamLeaderAccess() throws Exception {
        jdbc.execute("""
            INSERT INTO unit_memberships(unit_id,user_id,joined_at)
            VALUES (20,6,'2020-01-01'),(20,7,'2020-01-01'),(20,3,'2020-01-01');
            INSERT INTO user_roles(user_id,role_id,unit_id,assigned_at)
            SELECT 7,role_id,20,TIMESTAMPTZ '2020-01-01' FROM roles WHERE code='MINISTRY_LEADER';
            INSERT INTO user_roles(user_id,role_id,unit_id,assigned_at)
            SELECT 6,role_id,20,TIMESTAMPTZ '2020-01-01' FROM roles WHERE code='MINISTRY_ASSISTANT';
            -- Even a mistakenly assigned cell role must not grant team leader access.
            INSERT INTO user_roles(user_id,role_id,unit_id,assigned_at)
            SELECT 3,role_id,20,TIMESTAMPTZ '2020-01-01' FROM roles WHERE code='CELL_ASSISTANT';
            """);
        long id=create("UNIT_LEADERS",20L);
        for(long viewer:List.of(1L,4L,6L,7L)) mvc.perform(get("/api/prayers/"+id).with(as(viewer))).andExpect(status().isOk());
        for(long viewer:List.of(2L,3L,5L)) mvc.perform(get("/api/prayers/"+id).with(as(viewer))).andExpect(status().isNotFound());
        jdbc.update("UPDATE user_roles SET ended_at=CURRENT_TIMESTAMP WHERE user_id=7 AND unit_id=20");
        mvc.perform(get("/api/prayers/"+id).with(as(7))).andExpect(status().isNotFound());
        jdbc.update("UPDATE unit_memberships SET ended_at=CURRENT_TIMESTAMP WHERE user_id=6 AND unit_id=20");
        mvc.perform(get("/api/prayers/"+id).with(as(6))).andExpect(status().isNotFound());
    }

    @Test void localFrontendPreflightIsAllowedButOtherOriginsAreRejected() throws Exception {
        mvc.perform(options("/api/prayers").header("Origin","http://localhost:3000")
            .header("Access-Control-Request-Method","POST")
            .header("Access-Control-Request-Headers","authorization,content-type"))
            .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin","http://localhost:3000"));
        mvc.perform(options("/api/prayers").header("Origin","https://untrusted.example.com")
            .header("Access-Control-Request-Method","POST"))
            .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

}
