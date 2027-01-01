import kh.edu.istad.iam.IamServiceApplication;
import kh.edu.istad.iam.application.command.RegisterUserCommand;
import kh.edu.istad.iam.application.usecase.user.RegisterUserUseCase;
import kh.edu.istad.iam.domain.entity.Profile;
import org.springframework.boot.SpringApplication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import org.springframework.context.annotation.Bean;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Standalone launcher for the disposable local IAM database only. */
public class LocalIam {
    // Deliver only synthetic challenges into the launcher's private, ephemeral mailbox.
    @Bean
    JavaMailSender localDelivery() {
        return new JavaMailSenderImpl() {
            @Override
            public void send(MimeMessage message) {
                try {
                    String to = message.getAllRecipients()[0].toString();
                    if (!to.matches("(alpha|beta)@example[.]invalid")) throw new IllegalArgumentException();
                    String body = html(message);
                    var match = java.util.regex.Pattern.compile(">\\s*([0-9]{6})\\s*<").matcher(body);
                    if (!match.find()) throw new IllegalArgumentException();
                    Files.writeString(Path.of(to.split("@")[0] + ".mail"), match.group(1));
                } catch (Exception ex) {
                    throw new IllegalStateException("Local delivery failed", ex);
                }
            }
            private String html(Part part) throws Exception {
                if (part.getContent() instanceof Multipart multi) return html(multi.getBodyPart(0));
                return part.getContent().toString();
            }
        };
    }

    public static void main(String[] args) throws Exception {
        String jdbc = System.getenv("SPRING_DATASOURCE_URL");
        if (jdbc == null || !jdbc.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/verify_iam_[a-f0-9]+")
                || Files.size(Path.of(".env")) != 0)
            throw new IllegalStateException("Use verification/verify_services.py");
        String base = "http://127.0.0.1:" + Integer.parseInt(System.getenv("CHECK_WEB_PORT"));
        System.setProperty("IAM_ADMIN_PASSWORD_HASH", new BCryptPasswordEncoder().encode(UUID.randomUUID().toString()));
        var context = new SpringApplication(IamServiceApplication.class, LocalIam.class).run();
        var repo = context.getBean(RegisteredClientRepository.class);
        if (repo.findByClientId("local-market") != null) throw new IllegalStateException("Expected a clean database");
        repo.save(RegisteredClient.withId(UUID.randomUUID().toString()).clientId("local-market")
                .clientName("ISTAD Market isolated")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(base + "/api/auth/callback").postLogoutRedirectUri(base + "/")
                .scope("openid").scope("profile").scope("customer.read").scope("orders.read")
                .clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(true).build())
                .build());
        var register = context.getBean(RegisterUserUseCase.class);
        for (String name : new String[]{"alpha", "beta"}) {
            register.execute(new RegisterUserCommand(name, name + "@example.invalid",
                    System.getenv("CHECK_" + name.toUpperCase()), Profile.of(name, "Local", "en")));
        }
        System.out.println("MARKET_READY");
    }
}
