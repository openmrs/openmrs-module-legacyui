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

import javax.servlet.http.HttpServletRequest;

import org.apache.commons.lang3.StringUtils;
import org.owasp.encoder.Encode;

public class XSSUtil {
	
	public static String sanitize(HttpServletRequest request, String name, String value) {
		String queryString = request.getQueryString();
		if (StringUtils.isNotBlank(queryString)
		        && (queryString.contains("&" + name + "=") || queryString.contains("?" + name + "="))) {
			return Encode.forUri(value);
		}
		
		return Encode.forHtmlContent(value);
	}

	/**
	 * HTML-encodes a request body without encoding it a second time when it is already encoded.
	 * <p>
	 * Values saved through this filter are stored encoded, and REST clients can post such a value back
	 * unchanged. Reversing one level of the entities this filter produces before encoding keeps such a
	 * value at one level of encoding ({@code a &lt; b} stays {@code a &lt; b}) instead of turning it into
	 * {@code a &amp;lt; b}. Raw input is encoded as before. Other entities, such as {@code &quot;}, are
	 * left as they are, so a JSON body stays valid.
	 * <p>
	 * Request parameters are not handled this way, see {@link #sanitize}: code that receives XML as a
	 * parameter (e.g. the address template and HTML form admin pages) unescapes it exactly once, which
	 * only gives back the submitted XML if the filter always adds one level of encoding.
	 *
	 * @param value the request body
	 * @return the body with {@code <}, {@code >} and {@code &} encoded once
	 */
	public static String encodeRequestBody(String value) {
		return Encode.forHtmlContent(unescapeFilterEntities(value));
	}

	private static String unescapeFilterEntities(String value) {
		// a single pass, so that "&amp;lt;" becomes "&lt;" (one level) and not "<"
		return StringUtils.replaceEach(value, new String[] { "&lt;", "&gt;", "&amp;" }, new String[] { "<", ">", "&" });
	}
}
