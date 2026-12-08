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

import static org.junit.Assert.assertEquals;

import org.apache.commons.lang3.StringEscapeUtils;
import org.junit.Test;
import org.springframework.mock.web.MockHttpServletRequest;

public class XSSUtilTest {

	private String sanitize(String value) {
		return XSSUtil.sanitize(new MockHttpServletRequest("POST", "/test"), "text", value);
	}

	@Test
	public void sanitize_shouldEncodeRawHtmlCharacters() {
		assertEquals("a &lt; b &amp; c &gt; d", sanitize("a < b & c > d"));
	}

	@Test
	public void sanitize_shouldEncodeEntitiesInParametersAgain() {
		// parameters are always encoded one more level, as code that unescapes them once relies on it
		assertEquals("a &amp;lt; b &amp;amp; c &amp;gt; d", sanitize("a &lt; b &amp; c &gt; d"));
	}

	@Test
	public void sanitize_shouldGiveBackTheSubmittedXmlAfterOneUnescape() {
		// e.g. the HTML form admin page in htmlformentry and AddressTemplateController call unescapeXml on the parameter
		String xml = "<htmlform><label>BP &gt; 140 &amp; HR &lt; 60</label><script>if (a &lt; b) {}</script></htmlform>";
		assertEquals(xml, StringEscapeUtils.unescapeXml(sanitize(xml)));
	}

	@Test
	public void sanitize_shouldKeepUriEncodingParametersFromTheQueryString() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/test");
		request.setQueryString("a=1&text=x");
		assertEquals("a%20%3Cb%3E", XSSUtil.sanitize(request, "text", "a <b>"));
	}

	@Test
	public void encodeRequestBody_shouldEncodeRawHtmlCharacters() {
		assertEquals("a &lt; b &amp; c &gt; d", XSSUtil.encodeRequestBody("a < b & c > d"));
	}

	@Test
	public void encodeRequestBody_shouldNotEncodeAlreadyEncodedTextAgain() {
		assertEquals("a &lt; b &amp; c &gt; d", XSSUtil.encodeRequestBody("a &lt; b &amp; c &gt; d"));
	}

	@Test
	public void encodeRequestBody_shouldBeIdempotent() {
		String once = XSSUtil.encodeRequestBody("BP > 140 & HR < 60");
		assertEquals(once, XSSUtil.encodeRequestBody(once));
		assertEquals(once, XSSUtil.encodeRequestBody(XSSUtil.encodeRequestBody(once)));
	}

	@Test
	public void encodeRequestBody_shouldEncodeScriptTagsWhetherRawOrAlreadyEncoded() {
		assertEquals("&lt;script&gt;alert(1)&lt;/script&gt;", XSSUtil.encodeRequestBody("<script>alert(1)</script>"));
		assertEquals("&lt;script&gt;alert(1)&lt;/script&gt;", XSSUtil.encodeRequestBody("&lt;script&gt;alert(1)&lt;/script&gt;"));
	}

	@Test
	public void encodeRequestBody_shouldNotDecodeEntitiesTheFilterDoesNotProduce() {
		assertEquals("say &amp;quot;hi&amp;quot; &amp;#60;", XSSUtil.encodeRequestBody("say &quot;hi&quot; &#60;"));
	}

	@Test
	public void encodeRequestBody_shouldDecodeOnlyOneLevelOfEncoding() {
		// a value that is already double-encoded stays double-encoded, and does not gain a third level
		assertEquals("&amp;lt;", XSSUtil.encodeRequestBody("&amp;lt;"));
	}
}
