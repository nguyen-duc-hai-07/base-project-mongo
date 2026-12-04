package org.oplearn.project;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableAsync
public class OpLearnApplication {

  public static void main(String[] args) {
    // On Windows with SSL-scanning antivirus, trust Windows Root CA store for outbound SMTP/HTTPS.
    String os = System.getProperty("os.name", "").toLowerCase();
    if (os.contains("win")
        && System.getProperty("javax.net.ssl.trustStore") == null
        && System.getProperty("javax.net.ssl.trustStoreType") == null) {
      System.setProperty("javax.net.ssl.trustStoreType", "Windows-ROOT");
      System.setProperty("javax.net.ssl.trustStoreProvider", "SunMSCAPI");
    }

    SpringApplication.run(OpLearnApplication.class, args);
  }
}
