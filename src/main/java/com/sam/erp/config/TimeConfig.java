package com.sam.erp.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.sam.erp.SamErpApplication;

/**
 * Single source of "now" for business dates (business rule 1). Services ask this
 * clock for today's Honduras date instead of calling LocalDate.now() directly,
 * so tests can pin the date and time.
 */
@Configuration
public class TimeConfig {

	@Bean
	Clock clock() {
		return Clock.system(ZoneId.of(SamErpApplication.ZONA_HORARIA));
	}

}
