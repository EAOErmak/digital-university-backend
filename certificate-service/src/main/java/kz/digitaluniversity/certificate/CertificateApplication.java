package kz.digitaluniversity.certificate;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import kz.digitaluniversity.eda.EdaConfiguration;
@SpringBootApplication
@Import(EdaConfiguration.class)
public class CertificateApplication {
 public static void main(String[] args) { SpringApplication.run(CertificateApplication.class,args); }
}
