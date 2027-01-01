package docs;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.util.HtmlUtils;
import org.thymeleaf.IEngineConfiguration;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.StringTemplateResolver;
import org.thymeleaf.templateresource.ITemplateResource;
import org.thymeleaf.templateresource.StringTemplateResource;

import io.github.devers2.s2util.exception.S2RuntimeException;
import io.github.devers2.s2util.json.S2JsonUtil;
import io.github.devers2.s2util.message.S2Localizable;
import io.github.devers2.s2util.message.S2MessageKey;
import io.github.devers2.s2util.validation.S2BeanValidation;
import io.github.devers2.s2util.validation.S2RuleType;
import io.github.devers2.s2util.validation.S2ValidationException;
import io.github.devers2.s2util.validation.S2Validator;
import io.github.devers2.s2util.validation.spring.S2BindValidator;
import io.github.devers2.s2util.validation.spring.S2SpringValidator;

/**
 * 컨트롤러·화면 예제를 Spring MVC 와 Thymeleaf 로 실행한다. 처음 연 화면과 오류 뒤 다시 그린 화면에 모두 규칙 JSON 이 있고, 스크립트 주소가
 * 컨텍스트 경로를 따르는지 본다. "//@" 줄과 "@html" 문자열이 문서의 예제로 바뀐다(build.gradle.kts 의 generateDocExamples)
 */
class WebExamples {

    // ---- 예제가 쓰는 클래스 ----

    public static class UserCommand {
        String userId;
        String name;
        String password;
        String confirmPassword;
        String passwordCheck;
        String userType;
        String paymentMethod;
        String cardNumber;
    }

    public static class SignupCommand {
        String userId;
        String email;
        String password;
        String confirmPassword;
    }

    public static class UserDTO {
        String name;
        String email;
        String password;
    }

    public static class MemberDTO {
        String userId;
        String userPw;
        String confirmPw;
        String email;

        public String getUserId() {
            return userId;
        }

        public String getUserPw() {
            return userPw;
        }

        public String getConfirmPw() {
            return confirmPw;
        }
    }

    static class CodeService {
        String label() {
            return "ID";
        }
    }

    static class UserService {
        void createUser(Object command) {
        }
    }

    static class MemberService {
        void join(MemberDTO member) {
        }
    }

    static final UserService userService = new UserService();
    static final MemberService memberService = new MemberService();

    /** 예제의 폼 클래스에는 getter·setter 가 생략돼 있으므로 필드에 바로 바인딩한다 */
    @ControllerAdvice
    static class FieldBinding {
        @InitBinder
        void useFields(WebDataBinder binder) {
            binder.initDirectFieldAccess();
        }
    }

    // ---- 도우미 ----

    static final String SCRIPT = "/app/s2-util/js/s2.validator.js";

    /** 뷰 이름마다 HTML 예제를 그리는 MockMvc */
    static MockMvc mvc(Object controller, Map<String, String> pages) {
        var templates = new StringTemplateResolver() {
            @Override
            protected ITemplateResource computeTemplateResource(IEngineConfiguration configuration, String ownerTemplate, String template,
                    Map<String, Object> attributes) {
                return new StringTemplateResource(pages.get(template));
            }
        };
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(templates);
        var views = new ThymeleafViewResolver();
        views.setTemplateEngine(engine);
        views.setCharacterEncoding("UTF-8");
        return MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new FieldBinding()).setViewResolvers(views)
                .defaultRequest(get("/").contextPath("/app").locale(Locale.KOREAN)).build();
    }

    static String html(MockMvc mvc, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse().getContentAsString();
    }

    /** 폼에 실린 규칙 JSON 의 필드 이름(적은 순서) */
    static List<?> ruleFields(String html) {
        var rules = java.util.regex.Pattern.compile("data-s2-rules=\"([^\"]+)\"").matcher(html);
        assertTrue(rules.find(), "폼에 규칙이 없음: " + html);
        var json = S2JsonUtil.parseObject(HtmlUtils.htmlUnescape(rules.group(1)));
        return ((List<?>) json.get("fields")).stream().map(field -> ((Map<?, ?>) field).get("name")).toList();
    }

    // ---- README 방식 B ----

    @Controller
    static class ReadmeController {
        //@example README: private S2Validator<UserCommand> profileValidator()
    }

    @Test
    void readmeForm() throws Exception {
        var mvc = mvc(new ReadmeController(), Map.of("sign-up", "@html README: id=\"joinForm\""));
        var fields = List.of("name", "password", "passwordCheck", "userType", "paymentMethod", "cardNumber");

        var opened = html(mvc, get("/app/sign-up"));
        assertEquals(fields, ruleFields(opened));
        assertTrue(opened.contains("action=\"/app/sign-up\""), opened);
        assertTrue(opened.contains("src=\"" + SCRIPT + "\""), opened);

        assertEquals(fields, ruleFields(html(mvc, post("/app/sign-up"))));
        mvc.perform(post("/app/sign-up").param("name", "a").param("password", "p").param("passwordCheck", "q").param("userType", "SELLER")
                .param("paymentMethod", "CASH")).andExpect(model().attributeErrorCount("command", 2));
    }

    // ---- README 방식 C · s2-validator README 2.9 ----

    interface Readme {
        //@example README: class JoinController {
    }

    interface ModuleReadme {
        //@example s2-validator/README: class JoinController {
    }

    @Test
    void beanValidationForm() throws Exception {
        for (Object controller : List.of(new Readme.JoinController(), new ModuleReadme.JoinController())) {
            var mvc = mvc(controller, Map.of("join", "<form th:data-s2-rules=\"${rules}\"></form>"));
            var fields = List.of("name", "age", "phone", "interests", "vipCode", "bizNo");
            assertEquals(java.util.Set.copyOf(fields), java.util.Set.copyOf(ruleFields(html(mvc, get("/app/join")))));
            assertEquals(java.util.Set.copyOf(fields), java.util.Set.copyOf(ruleFields(html(mvc, post("/app/join")))));
            mvc.perform(post("/app/join").param("type", "VIP").param("bizNo", "1")) // 두 검증의 오류가 함께
                    .andExpect(model().attributeHasFieldErrors("joinForm", "name", "age", "vipCode", "bizNo"));
        }
    }

    // ---- GUIDE_VALIDATOR ----

    interface Guide {
        //@example GUIDE_VALIDATOR: public class MemberController {

        //@example GUIDE_VALIDATOR: public class AuthController {
    }

    @Controller
    static class GuideController {
        final S2BindValidator.BoundContext<SignupCommand> signup = new Guide.AuthController().signup;

        //@example GUIDE_VALIDATOR: public String signupPage(

        //@example GUIDE_VALIDATOR: return signupPage(command, model);
    }

    @Test
    void guideForm() throws Exception {
        var mvc = mvc(new GuideController(), Map.of("signup", "@html GUIDE_VALIDATOR: id=\"signupForm\""));
        var fields = List.of("userId", "email", "password", "confirmPassword");
        var opened = html(mvc, get("/app/signup"));
        assertEquals(fields, ruleFields(opened));
        assertTrue(opened.contains("src=\"" + SCRIPT + "\""), opened);

        var rejected = html(mvc, post("/app/signup").param("password", "secret123")); // 비밀번호 확인이 빔
        assertEquals(fields, ruleFields(rejected));
        assertEquals(3, rejected.split("class=\"text-danger\">[^<]+<", -1).length - 1, rejected);
    }

    @Test
    void guideController() throws Exception {
        var mvc = mvc(new Guide.MemberController(), Map.of("member/join", "<p></p>"));
        mvc.perform(post("/app/member/join")).andExpect(model().attributeHasFieldErrors("userDTO", "email", "password"));
    }

    static class GuideConstructorBinding {
        static class SignupController {
            //@example GUIDE_VALIDATOR: public SignupController(CodeService codeService)

            S2Validator<SignupCommand> signupRules() {
                return S2Validator.<SignupCommand>builder().field("userId", codeService.label()).build();
            }
        }
    }

    static class GuideBeanValidation {
        static class JoinForm extends Readme.JoinForm {
        }

        static final S2Validator<JoinForm> EXTRA_RULES = S2Validator.<JoinForm>builder().field("vipCode").build();

        void browserRules(Model model, Locale locale) {
            //@part GUIDE_VALIDATOR: S2Validator<JoinForm> browser
        }

        //@part GUIDE_VALIDATOR: EXTRA_RULES
    }

    // ---- MANUAL ----

    @Controller
    static class ManualController {
        //@example MANUAL: private S2Validator<UserCommand> signupRules()

        //@example MANUAL: public String signupPage(Model model)

        //@example MANUAL: return signupPage(model);
    }

    @Test
    void manualForm() throws Exception {
        var mvc = mvc(new ManualController(), Map.of("signup", "@html MANUAL: id=\"signupForm\""));
        var fields = List.of("userId", "password", "confirmPassword");
        var opened = html(mvc, get("/app/signup"));
        assertEquals(fields, ruleFields(opened));
        assertTrue(opened.contains("method=\"post\""), opened);
        assertTrue(opened.contains("src=\"" + SCRIPT + "\""), opened);
        assertEquals(fields, ruleFields(html(mvc, post("/app/signup"))));
        mvc.perform(post("/app/signup").param("userId", "a").param("password", "secret123"))
                .andExpect(model().attributeHasFieldErrors("command", "confirmPassword"));
    }

    @Controller
    static class ManualJoinController {
        //@example MANUAL: return "joinForm";
    }

    static class ManualConstructorBinding {
        static class SignupController {
            //@example MANUAL: public SignupController(CodeService codeService)

            S2Validator<SignupCommand> signupRules() {
                return S2Validator.<SignupCommand>builder().field("userId", codeService.label()).build();
            }
        }
    }

    static class ManualSpringValidator {
        static class JoinForm extends Readme.JoinForm {
        }

        //@example MANUAL: JOIN_RULES));
    }

    @Test
    void manualControllers() throws Exception {
        mvc(new ManualJoinController(), Map.of("joinForm", "<p></p>")).perform(post("/app/join"))
                .andExpect(model().attributeHasFieldErrors("userDTO", "name"));
        assertTrue(new GuideConstructorBinding.SignupController(new CodeService()).signup.getRulesJson().contains("userId"));
        assertTrue(new ManualConstructorBinding.SignupController(new CodeService()).signup.getRulesJson().contains("userId"));
    }

    static class ManualErrors {
        void upload(String path, String fileName) {
            //@part MANUAL: throw new S2RuntimeException("File already exists: "
        }

        //@part MANUAL: S2Localizable.localizedMessageOrDefault(e, locale)

        //@part MANUAL: @ExceptionHandler(S2ValidationException.class)
    }

    @Test
    void errorMessages() {
        var errors = new ManualErrors();
        var failure = assertThrows(S2RuntimeException.class, () -> errors.upload("/data/a.txt", "a.txt"));
        assertFalse(errors.handle(failure, Locale.KOREAN).getBody().contains("/data/")); // 내부 경로는 보이지 않음
        var invalid = assertThrows(S2ValidationException.class, () -> S2Validator.check("", "ID").rule(S2RuleType.REQUIRED).validate());
        assertEquals(invalid.getMessage(), errors.handle(invalid).getBody());
    }

    // ---- s2-validator README 2.7 ----

    interface Module {
        //@example s2-validator/README: public class MemberController {
    }

    @Test
    void moduleReadmeForm() throws Exception {
        var mvc = mvc(new Module.MemberController(), Map.of("member/join", "@html s2-validator/README: <!DOCTYPE html>"));
        var fields = List.of("userId", "userPw", "confirmPw", "email");
        var opened = html(mvc, get("/app/member/join"));
        assertEquals(fields, ruleFields(opened));
        assertTrue(opened.contains("action=\"/app/member/join\""), opened);
        assertTrue(opened.contains("src=\"" + SCRIPT + "\""), opened);

        var rejected = html(mvc, post("/app/member/join").param("userPw", "secret123"));
        assertEquals(fields, ruleFields(rejected));
        assertEquals(2, rejected.split("style=\"color: red;\">[^<]+<", -1).length - 1, rejected);
    }

    // ---- 스크립트를 불러오는 방법 ----

    // 화면 조각: 숨은 필드의 오류 자리, 오류 표시 바꾸기, 실시간 검증 (동작은 browser-test 가 확인)
    //@skip README: name="profileImage_error"
    //@skip s2-validator/README: name="profileImage_error"
    //@skip MANUAL: name="termsAgreed_error"
    //@skip MANUAL: S2Validator.setRenderer(
    //@skip MANUAL: data-s2-live="blur"

    @Controller
    static class ScriptController {
        @GetMapping("/script")
        String script() {
            return "script";
        }
    }

    /** 한 화면의 스크립트는 모두 같은 주소여야 한다. 주소가 다르면 모듈이 두 번 실행돼 폼을 두 번 검증한다 */
    @Test
    void scriptAddressesFollowTheContextPath() throws Exception {
        for (String script : List.of(
                "@html README: \n  import(/*[[", "@html README: getElementById('ajaxBtn')",
                "@html s2-validator/README: <script type=\"module\" th:src", "@html s2-validator/README: \n    import(/*[[",
                "@html s2-validator/README: <script type=\"importmap\"", "@html s2-validator/README: getElementById('ajaxSubmitBtn')")) {
            var page = html(mvc(new ScriptController(), Map.of("script", script)), get("/app/script")).replace("\\/", "/");
            assertTrue(page.contains("\"" + SCRIPT + "\""), page);
            assertFalse(page.contains("import('/s2-util/"), page);
        }
    }
}
