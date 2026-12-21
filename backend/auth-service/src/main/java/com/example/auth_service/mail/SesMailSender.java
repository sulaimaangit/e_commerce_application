package com.example.auth_service.mail;

import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.Message;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

/**
 * Sends through Amazon SES (API v2). Credentials come from the AWS default provider chain (an instance or task role on
 * AWS, environment variables or a profile elsewhere); nothing is configured here. The client is only built when
 * MAIL_PROVIDER=ses.
 */
public class SesMailSender implements MailSender {
    private final SesV2Client client;
    private final String from;

    public SesMailSender(SesV2Client client, String from) {
        this.client = client;
        this.from = from;
    }

    public static SesV2Client defaultClient(String region) {
        var builder = SesV2Client.builder().httpClientBuilder(UrlConnectionHttpClient.builder());
        if (region != null && !region.isBlank()) builder.region(Region.of(region.trim()));
        return builder.build();
    }

    @Override
    public void send(MailMessage message) {
        client.sendEmail(SendEmailRequest.builder()
                .fromEmailAddress(from)
                .destination(Destination.builder().toAddresses(message.to()).build())
                .content(EmailContent.builder()
                        .simple(Message.builder()
                                .subject(utf8(message.subject()))
                                .body(Body.builder().html(utf8(message.html())).text(utf8(message.text())).build())
                                .build())
                        .build())
                .build());
    }

    private static Content utf8(String data) {
        return Content.builder().data(data).charset("UTF-8").build();
    }
}
