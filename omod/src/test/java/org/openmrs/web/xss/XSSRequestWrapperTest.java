/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. OpenMRS is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) OpenMRS Inc. OpenMRS is a registered trademark and the OpenMRS
 * graphic logo is a trademark of OpenMRS Inc.
 */
package org.openmrs.web.xss;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;

import org.apache.commons.io.IOUtils;
import org.junit.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.support.DefaultMultipartHttpServletRequest;

public class XSSRequestWrapperTest {

	private static final String ENCODED = "BP &gt; 140 &amp; HR &lt; 60";

	@Test
	public void getParameter_shouldEncodeRawTextOnce() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/test");
		request.addParameter("note", "BP > 140 & HR < 60");
		assertEquals(ENCODED, new XSSRequestWrapper(request).getParameter("note"));
	}

	@Test
	public void getParameter_shouldNotDoubleEncodeAValuePostedBackUnchanged() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/test");
		request.addParameter("note", ENCODED);
		assertEquals(ENCODED, new XSSRequestWrapper(request).getParameter("note"));
	}

	@Test
	public void getParameterValues_shouldNotDoubleEncodeAValuePostedBackUnchanged() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/test");
		request.addParameter("note", ENCODED, "a < b");
		assertArrayEquals(new String[] { ENCODED, "a &lt; b" }, new XSSRequestWrapper(request).getParameterValues("note"));
	}

	@Test
	public void getInputStream_shouldNotDoubleEncodeAJsonBodyPostedBackUnchanged() throws Exception {
		// a REST client reads the stored (encoded) value and posts it back as-is
		String body = "{\"value\":\"" + ENCODED + "\"}";
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/ws/rest/v1/obs/abc");
		request.setContent(body.getBytes(StandardCharsets.UTF_8));
		String filtered = IOUtils.toString(new XSSRequestWrapper(request).getInputStream(), StandardCharsets.UTF_8.name());
		assertEquals(body, filtered);
	}

	@Test
	public void getInputStream_shouldEncodeRawTextAndKeepJsonQuotes() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/ws/rest/v1/obs/abc");
		request.setContent("{\"value\":\"<b> & &quot;x&quot;\"}".getBytes(StandardCharsets.UTF_8));
		String filtered = IOUtils.toString(new XSSRequestWrapper(request).getInputStream(), StandardCharsets.UTF_8.name());
		assertEquals("{\"value\":\"&lt;b&gt; &amp; &amp;quot;x&amp;quot;\"}", filtered);
	}

	@Test
	public void getInputStream_shouldReturnTheBodyAsUtf8() throws Exception {
		// the body is read as UTF-8, so it must be written back as UTF-8 whatever the platform's default charset is
		String body = "{\"value\":\"Fièvre &gt; 3 jours, enfant de 2 ans – Ɛ\"}";
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/ws/rest/v1/obs/abc");
		request.setContent(body.getBytes(StandardCharsets.UTF_8));
		String filtered = IOUtils.toString(new XSSRequestWrapper(request).getInputStream(), StandardCharsets.UTF_8.name());
		assertEquals(body, filtered);
	}

	@Test
	public void multipartGetParameter_shouldNotDoubleEncodeAValuePostedBackUnchanged() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/test");
		request.addParameter("note", ENCODED);
		request.addParameter("other", "a < b");
		XSSMultipartRequestWrapper wrapper = new XSSMultipartRequestWrapper(
		        new DefaultMultipartHttpServletRequest(request, new LinkedMultiValueMap<String, MultipartFile>(),
		                new HashMap<String, String[]>(), new HashMap<String, String>()));
		assertEquals(ENCODED, wrapper.getParameter("note"));
		assertEquals("a &lt; b", wrapper.getParameter("other"));
		assertArrayEquals(new String[] { ENCODED }, wrapper.getParameterValues("note"));
	}
}
