package com.applyflow.identity_service;

import com.applyflow.identity_service.enums.OTPPurpose;
import com.applyflow.identity_service.services.impl.SmtpEmailService;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@RequiredArgsConstructor
class IdentityServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
