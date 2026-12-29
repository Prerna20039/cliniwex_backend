package com.clinic.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@org.springframework.context.annotation.Import(Containers.class)
@SpringBootTest
@org.springframework.test.annotation.DirtiesContext
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
