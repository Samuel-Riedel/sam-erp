package com.sam.erp;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** Task 5.1: the PWA files are public, the data behind them is not. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class FrontendShellTests {

	@Autowired
	private MockMvc mvc;

	@Test
	void rootOpensTheAppWithoutLoggingIn() throws Exception {
		mvc.perform(get("/"))
				.andExpect(status().isOk())
				.andExpect(forwardedUrl("index.html"));
	}

	@Test
	void appFilesArePublicAndCarryAStrictContentSecurityPolicy() throws Exception {
		mvc.perform(get("/index.html"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("id=\"form-login\"")))
				.andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
				.andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")));
		mvc.perform(get("/js/app.js")).andExpect(status().isOk());
		mvc.perform(get("/js/api.js")).andExpect(status().isOk());
		mvc.perform(get("/js/honduras.js")).andExpect(status().isOk());
		mvc.perform(get("/js/inicio.js")).andExpect(status().isOk());
		mvc.perform(get("/js/dom.js")).andExpect(status().isOk());
		mvc.perform(get("/js/inventario.js")).andExpect(status().isOk());
		mvc.perform(get("/js/kardex.js")).andExpect(status().isOk());
		mvc.perform(get("/js/clientes.js")).andExpect(status().isOk());
		mvc.perform(get("/css/app.css")).andExpect(status().isOk());
		mvc.perform(get("/img/icono.svg")).andExpect(status().isOk());
		mvc.perform(head("/index.html")).andExpect(status().isOk());
	}

	@Test
	void apiStillNeedsAToken() throws Exception {
		mvc.perform(get("/api/clientes")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
	}

	@Test
	void unknownPathsOutsideTheAppAreNotPublic() throws Exception {
		mvc.perform(get("/application.yml")).andExpect(status().isUnauthorized());
	}

}
