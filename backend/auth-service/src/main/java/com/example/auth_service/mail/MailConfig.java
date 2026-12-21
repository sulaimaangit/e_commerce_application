package com.example.auth_service.mail;

import java.util.Properties;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Chooses how mail leaves the service. MAIL_PROVIDER=smtp (default) uses SMTP_HOST/SMTP_PORT (Mailpit in the compose
 * file); MAIL_PROVIDER=ses uses Amazon SES with the AWS default credential chain.
 */
@Configuration
public class MailConfig {

    @Bean
    MailSender mailSender(@Value("${app.mail.provider:smtp}") String provider,
            @Value("${app.mail.from:RigForge <no-reply@rigforge.local>}") String from,
            @Value("${app.mail.smtp.host:localhost}") String host,
            @Value("${app.mail.smtp.port:1025}") int port,
            @Value("${app.mail.smtp.username:}") String username,
            @Value("${app.mail.smtp.password:}") String password,
            @Value("${app.mail.smtp.starttls:false}") boolean startTls,
            @Value("${app.mail.ses.region:}") String region) {
        if ("ses".equalsIgnoreCase(provider.trim())) {
            return new SesMailSender(SesMailSender.defaultClient(region), from);
        }
        if (!"smtp".equalsIgnoreCase(provider.trim())) {
            throw new IllegalStateException("MAIL_PROVIDER must be smtp or ses, not '" + provider + "'");
        }
        JavaMailSenderImpl smtp = new JavaMailSenderImpl();
        smtp.setHost(host);
        smtp.setPort(port);
        smtp.setDefaultEncoding("UTF-8");
        boolean authenticated = username != null && !username.isBlank();
        if (authenticated) {
            smtp.setUsername(username);
            smtp.setPassword(password);
        }
        Properties properties = smtp.getJavaMailProperties();
        properties.put("mail.smtp.auth", String.valueOf(authenticated));
        properties.put("mail.smtp.starttls.enable", String.valueOf(startTls));
        properties.put("mail.smtp.connectiontimeout", "5000");
        properties.put("mail.smtp.timeout", "10000");
        properties.put("mail.smtp.writetimeout", "10000");
        return new SmtpMailSender(smtp, from);
    }

    /** Mail is sent off the request thread, so a slow or broken mail server never delays or fails a request. */
    @Bean(name = "mailExecutor")
    Executor mailExecutor(@Value("${app.mail.async:true}") boolean async) {
        if (!async) return new SyncTaskExecutor(); // tests
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("mail-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(200);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(15);
        return executor;
    }
}
