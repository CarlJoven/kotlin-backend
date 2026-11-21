package com.main.mybackend

import org.junit.jupiter.api.Test
import com.main.mybackend.configs.Profiles
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles

@SpringBootTest
@ActiveProfiles(Profiles.DEV)
class MybackendApplicationTests {

	@Test
	fun contextLoads() {
	}

}
