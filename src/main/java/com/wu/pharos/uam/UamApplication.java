package com.wu.pharos.uam;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(exclude = org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class)
public class UamApplication {
  public static void main(String[] args) {
    SpringApplication.run(UamApplication.class, args);
  }
}
