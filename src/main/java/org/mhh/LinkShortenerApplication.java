package org.mhh;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
@EnableAsync
public class LinkShortenerApplication  {

    public static void main(String[] args)  {
        SpringApplication.run(LinkShortenerApplication .class, args);
    }
}
