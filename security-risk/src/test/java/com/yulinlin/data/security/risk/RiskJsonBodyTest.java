package com.yulinlin.data.security.risk;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yulinlin.data.security.SecurityCryptoProperties;
import com.yulinlin.data.security.auth.ISecurityManager;
import com.yulinlin.data.security.auth.IUserDetails;
import com.yulinlin.data.security.crypto.CryptoCodec;
import com.yulinlin.data.security.risk.RiskModels.*;
import com.yulinlin.data.security.web.CryptoRequestBodyAdvice;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.HttpEntity;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.HandlerMethod;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RiskJsonBodyTest {
    record PlayRequest(String videoId, String userId) {}

    @RestController static class Videos {
        final AtomicInteger calls = new AtomicInteger();
        @PostMapping("/play") @ApiRisk(value="video", resource="videoId")
        String play(@RequestBody PlayRequest body) { calls.incrementAndGet(); return body.videoId(); }
        @PostMapping("/play/{videoId}") @ApiRisk(value="video", resource="videoId")
        String path(@RequestBody PlayRequest body) { calls.incrementAndGet(); return body.videoId(); }
        @PostMapping("/form") @ApiRisk(value="video", resource="videoId")
        String form(@RequestParam("videoId") String videoId) { calls.incrementAndGet(); return videoId; }
        @PostMapping("/nested") @ApiRisk(value="video", resource="video.id")
        Object nested(@RequestBody Map<String,Object> body) { calls.incrementAndGet(); return body; }
        @PostMapping("/string") @ApiRisk(value="video", resource="videoId")
        String text(@RequestBody String body) { calls.incrementAndGet(); return body; }
        @PostMapping("/entity") @ApiRisk(value="video", resource="videoId")
        Object entity(HttpEntity<PlayRequest> body) { calls.incrementAndGet(); return body.getBody(); }
        @PostMapping("/optional") @ApiRisk(value="video", resource="videoId")
        String optional(@RequestBody(required=false) PlayRequest body) { calls.incrementAndGet(); return "ok"; }
        @PostMapping("/public-json")
        String publicJson(@RequestBody PlayRequest body) { return body.videoId(); }
        @GetMapping("/no-body") @ApiRisk(value="video", resource="videoId")
        String noBody() { calls.incrementAndGet(); return "ok"; }
    }

    final RiskService service = mock(RiskService.class);
    final ISecurityManager manager = mock(ISecurityManager.class);
    final IUserDetails user = mock(IUserDetails.class);
    final Videos controller = new Videos();
    final RiskWebMvcConfigurer checks = new RiskWebMvcConfigurer(service, () -> manager);
    final RiskRequestBodyAdvice advice = new RiskRequestBodyAdvice(checks, new ObjectMapper());
    final RiskWebTest.Registry registry = new RiskWebTest.Registry();

    RiskJsonBodyTest() {
        when(user.getUserId()).thenReturn("logged-in-user");
        when(manager.getUserDetails()).thenReturn(user);
        when(service.checkAndRecord(any())).thenReturn(new Decision(true, Status.ALLOWED, 0, List.of()));
        checks.addInterceptors(registry);
    }

    MockMvc mvc(Object... additionalAdvice) {
        var all = new java.util.ArrayList<>(List.of(additionalAdvice)); all.add(advice);
        return MockMvcBuilders.standaloneSetup(controller).addInterceptors(registry.interceptor())
                .setControllerAdvice(all.toArray()).build();
    }

    @Test void dtoBodyReachesControllerAndIdentityCannotBeSpoofedOrCountedTwice() throws Exception {
        var result = mvc().perform(post("/play").contentType(MediaType.APPLICATION_JSON)
                .content("{\"videoId\":\"v123\",\"userId\":\"victim\"}"))
                .andExpect(status().isOk()).andExpect(content().string("v123")).andReturn();
        assertEquals(1, controller.calls.get());
        registry.interceptor().preHandle(result.getRequest(), result.getResponse(),
                new HandlerMethod(controller, Videos.class.getDeclaredMethod("play", PlayRequest.class)));
        verify(service, times(1)).checkAndRecord(new BehaviorEvent("logged-in-user", "video", "v123"));
    }

    @Test void nestedNumericIdAndRawJsonStringAndHttpEntityAreSupported() throws Exception {
        var mvc = mvc();
        mvc.perform(post("/nested").contentType("application/problem+json").content("{\"video\":{\"id\":42}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.video.id").value(42));
        mvc.perform(post("/string").contentType(MediaType.APPLICATION_JSON).content("{\"videoId\":\"raw\"}"))
                .andExpect(status().isOk()).andExpect(content().string("{\"videoId\":\"raw\"}"));
        mvc.perform(post("/entity").contentType(MediaType.APPLICATION_JSON).content("{\"videoId\":\"entity\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.videoId").value("entity"));
        for (String resource : List.of("42", "raw", "entity"))
            verify(service).checkAndRecord(new BehaviorEvent("logged-in-user", "video", resource));
        assertEquals(3, controller.calls.get());
    }

    @Test void oneResourceAttributeUsesPathThenParametersThenJson() throws Exception {
        var mvc = mvc();
        String body = "{\"videoId\":\"body-video\"}";
        mvc.perform(post("/play/path-video").param("videoId", "query-video")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(content().string("body-video"));
        mvc.perform(post("/play").param("videoId", "query-video").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(content().string("body-video"));
        mvc.perform(post("/play").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(content().string("body-video"));
        mvc.perform(post("/form").contentType(MediaType.APPLICATION_FORM_URLENCODED).param("videoId", "form-video"))
                .andExpect(status().isOk()).andExpect(content().string("form-video"));
        mvc.perform(get("/no-body").param("videoId", "get-video")).andExpect(status().isOk());
        for (String id : List.of("path-video", "query-video", "body-video", "form-video", "get-video"))
            verify(service).checkAndRecord(new BehaviorEvent("logged-in-user", "video", id));
        verifyNoMoreInteractions(service);
        // An invalid higher-priority value must not silently fall back to the JSON value.
        mvc.perform(post("/play").param("videoId", " ").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        assertEquals(5, controller.calls.get());
    }

    @Test void optionalEmptyAndNonJsonBodiesStillCountAndParametersNeedNoBody() throws Exception {
        var mvc = mvc();
        mvc.perform(post("/optional").contentType(MediaType.APPLICATION_JSON)).andExpect(status().isOk());
        mvc.perform(post("/optional")).andExpect(status().isOk());
        mvc.perform(post("/optional").param("videoId", "query-only").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        mvc.perform(post("/string").contentType(MediaType.TEXT_PLAIN).content("plain text"))
                .andExpect(status().isOk()).andExpect(content().string("plain text"));
        verify(service, times(3)).checkAndRecord(new BehaviorEvent("logged-in-user", "video", null));
        verify(service).checkAndRecord(new BehaviorEvent("logged-in-user", "video", "query-only"));
        assertEquals(4, controller.calls.get());
        when(service.checkAndRecord(any())).thenReturn(new Decision(false, Status.BLOCKED, 1000, List.of()));
        mvc.perform(post("/optional").contentType(MediaType.APPLICATION_JSON)).andExpect(status().isTooManyRequests());
        assertEquals(4, controller.calls.get());
    }

    @Test void blockingStopsControllerAndAnonymousRequestIsRejectedBeforeJsonParsing() throws Exception {
        when(service.checkAndRecord(any())).thenReturn(new Decision(false, Status.BLOCKED, 1000, List.of()));
        var mvc = mvc();
        var result=mvc.perform(post("/play").contentType(MediaType.APPLICATION_JSON).content("{\"videoId\":\"v\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "1")).andReturn();
        assertInstanceOf(ApiRiskException.class,result.getResolvedException());
        assertEquals(0, controller.calls.get());
        when(manager.getUserDetails()).thenReturn(null);
        mvc.perform(post("/play").contentType(MediaType.APPLICATION_JSON).content("broken"))
                .andExpect(status().isUnauthorized());
        verify(service, times(1)).checkAndRecord(any());
    }

    @Test void jsonRiskRejectionUsesTheSameBusinessExceptionHandler() throws Exception {
        when(service.checkAndRecord(any())).thenReturn(new Decision(false,Status.BLOCKED,1000,List.of()));
        mvc(new RiskWebTest.BusinessRiskErrors()).perform(post("/play").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoId\":\"json-video\"}"))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Retry-After"))
                .andExpect(jsonPath("$.code").value("VIDEO_RISK"))
                .andExpect(jsonPath("$.message").value("请稍后再获取播放链接"));
        verify(service).checkAndRecord(new BehaviorEvent("logged-in-user","video","json-video"));
        assertEquals(0,controller.calls.get());
    }

    @Test void malformedJsonAndNonScalarResourcesCannotInvokeBusiness() throws Exception {
        var mvc = mvc();
        mvc.perform(post("/play").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest());
        for (String value : List.of("{}", "[]", "true", "\"\""))
            mvc.perform(post("/nested").contentType(MediaType.APPLICATION_JSON).content("{\"video\":{\"id\":" + value + "}}"))
                    .andExpect(status().isBadRequest());
        assertEquals(0, controller.calls.get());
        verifyNoInteractions(service);
    }

    @Test void absentResourceStillCountsAndUnannotatedJsonDoesNot() throws Exception {
        var mvc = mvc();
        mvc.perform(post("/play").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mvc.perform(post("/public-json").contentType(MediaType.APPLICATION_JSON).content("{\"videoId\":\"public\"}"))
                .andExpect(status().isOk()).andExpect(content().string("public"));
        verify(service).checkAndRecord(new BehaviorEvent("logged-in-user", "video", null));
        verifyNoMoreInteractions(service);
        mvc.perform(get("/no-body")).andExpect(status().isOk());
        verify(service, times(2)).checkAndRecord(new BehaviorEvent("logged-in-user", "video", null));
    }

    @Test void encryptedJsonIsCheckedAfterExistingCryptoAdviceDecryptsIt() throws Exception {
        var codec = mock(CryptoCodec.class);
        when(codec.decrypt(any(), eq("ciphertext"))).thenReturn("{\"videoId\":\"decrypted-video\"}");
        var crypto = new CryptoRequestBodyAdvice(codec, headers -> null, new SecurityCryptoProperties());
        mvc(crypto).perform(post("/play").contentType(MediaType.APPLICATION_JSON).content("ciphertext"))
                .andExpect(status().isOk()).andExpect(content().string("decrypted-video"));
        verify(service).checkAndRecord(new BehaviorEvent("logged-in-user", "video", "decrypted-video"));
        assertEquals(1, controller.calls.get());
    }

    @Test void autoConfigurationRegistersAdviceInRealMvcContext() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class,
                        WebMvcAutoConfiguration.class, RiskAutoConfiguration.class))
                .withBean(RiskService.class, () -> service).withBean(ISecurityManager.class, () -> manager)
                .withBean(Videos.class, () -> controller)
                .withPropertyValues("yulinlin.security.risk.enabled=true")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    assertNotNull(context.getBean(RiskRequestBodyAdvice.class));
                    MockMvcBuilders.webAppContextSetup(context).build()
                            .perform(post("/play").contentType(MediaType.APPLICATION_JSON).content("{\"videoId\":\"auto\"}"))
                            .andExpect(status().isOk()).andExpect(content().string("auto"));
                    verify(service).checkAndRecord(new BehaviorEvent("logged-in-user", "video", "auto"));
                });
    }
}
