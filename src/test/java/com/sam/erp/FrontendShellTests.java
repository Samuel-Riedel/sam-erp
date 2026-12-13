package com.sam.erp;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.test.web.servlet.MockMvc;

/** Tasks 5.1 and 5.5: the PWA files are public and installable, the data behind them is not. */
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

	@Test
	void manifestIsPublicAndAllItsIconsExist() throws Exception {
		String manifest = mvc.perform(get("/manifest.json"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith("application/json"))
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		List<String> iconos = com.jayway.jsonpath.JsonPath.read(manifest, "$.icons[*].src");
		assertThat(iconos).contains("/img/icono-192.png", "/img/icono-512.png", "/img/icono-maskable-512.png");
		for (String icono : iconos) {
			mvc.perform(get(icono)).andExpect(status().isOk());
		}
		mvc.perform(get("/img/apple-touch-icon.png")).andExpect(status().isOk());
		mvc.perform(get("/index.html"))
				.andExpect(content().string(containsString("rel=\"manifest\" href=\"/manifest.json\"")))
				.andExpect(content().string(containsString("rel=\"apple-touch-icon\"")));
	}

	/**
	 * The service worker saves a fixed list of files when it installs. If one of them is missing the whole
	 * install fails, and a new JS module left out of the list would break the app without internet.
	 */
	@Test
	void serviceWorkerIsPublicAndCachesEveryAppFile() throws Exception {
		String sw = mvc.perform(get("/sw.js"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith("text/javascript"))
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

		String lista = sw.substring(sw.indexOf("const ARCHIVOS = ["), sw.indexOf("];", sw.indexOf("const ARCHIVOS = [")));
		List<String> guardados = new ArrayList<>();
		Matcher ruta = Pattern.compile("'(/[^']*)'").matcher(lista);
		while (ruta.find()) {
			guardados.add(ruta.group(1));
		}
		assertThat(guardados).contains("/", "/index.html", "/manifest.json", "/css/app.css");
		for (String archivo : guardados) {
			mvc.perform(get(archivo)).andExpect(status().isOk());
		}

		Resource[] modulos = new PathMatchingResourcePatternResolver().getResources("classpath:static/js/*.js");
		assertThat(modulos).isNotEmpty();
		assertThat(guardados).containsAll(Arrays.stream(modulos).map(m -> "/js/" + m.getFilename()).toList());

		// Data is never cached: stock and customers always come live from the server.
		assertThat(sw).contains("url.pathname.startsWith('/api/')");
	}

}
