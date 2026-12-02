package com.njoytrip;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class NJoyTripApplicationTests {

	@Test
	void run() {
		try (MockedStatic<SpringApplication> mocked = Mockito.mockStatic(SpringApplication.class)) {
			NJoyTripApplication.main(new String[0]);

			mocked.verify(() -> SpringApplication.run(NJoyTripApplication.class, new String[0]));
		}
	}

}
