package com.sam.erp;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SamErpApplication {

	/** Official Honduras time (UTC-6, no daylight saving). Business rule 1 in CLAUDE.md. */
	public static final String ZONA_HORARIA = "America/Tegucigalpa";

	public static void main(String[] args) {
		// Must run before Spring starts, so every date, log line and JDBC
		// connection uses Honduras time, whatever the server's own timezone is.
		TimeZone.setDefault(TimeZone.getTimeZone(ZONA_HORARIA));
		SpringApplication.run(SamErpApplication.class, args);
	}

}
