package com.jobtrackr.notification.email;

import com.jobtrackr.notification.NotificationProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

@Configuration(proxyBeanMethods = false)
public class EmailConfig {

    @Bean
    EmailSender emailSender(NotificationProperties properties, ObjectProvider<JavaMailSender> mailSender) {
        JavaMailSender smtp = mailSender.getIfAvailable();
        if (properties.email().enabled() && smtp != null) {
            return new SmtpEmailSender(smtp, properties.email().from());
        }
        return new LoggingEmailSender();
    }
}
