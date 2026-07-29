package sv.timdev;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication
@EntityScan(basePackages = "sv.timdev.entity")
@EnableJpaRepositories(basePackages = "sv.timdev.repository")
@ComponentScan(basePackages = "sv.timdev")
@EnableJpaAuditing
public class SVTimdevApplication {

	public static void main(String[] args) {
		SpringApplication.run(SVTimdevApplication.class, args);
	}

}
