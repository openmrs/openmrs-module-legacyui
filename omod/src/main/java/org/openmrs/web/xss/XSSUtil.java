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

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.servlet.http.HttpServletRequest;

import org.apache.commons.lang3.StringUtils;
import org.owasp.encoder.Encode;

public class XSSUtil {

	/**
	 * The entities {@link Encode#forHtmlContent(String)} produces for {@code <}, {@code >} and
	 * {@code &}
	 */
	private static final Pattern FILTER_ENTITIES = Pattern.compile("&(lt|gt|amp);");

	public static String sanitize(HttpServletRequest request, String name, String value) {
		String queryString = request.getQueryString();
		if (StringUtils.isNotBlank(queryString)
		        && (queryString.contains("&" + name + "=") || queryString.contains("?" + name + "="))) {
			return Encode.forUri(value);
		}

		return encodeForHtmlContent(value);
	}

	/**
	 * HTML-encodes the given text without encoding it a second time when it is already encoded.
	 * <p>
	 * Values saved through this filter are stored encoded, and clients such as REST clients or forms
	 * that load a saved value can post that encoded value back. Reversing one level of the entities
	 * this filter produces before encoding keeps such a value at one level of encoding (
	 * {@code a &lt; b} stays {@code a &lt; b}) instead of turning it into {@code a &amp;lt; b}. Raw
	 * input is encoded as before. Other entities, such as {@code &quot;}, are left as they are, so a
	 * JSON request body stays valid.
	 *
	 * @param value the text to encode
	 * @return the text with {@code <}, {@code >} and {@code &} encoded once
	 */
	public static String encodeForHtmlContent(String value) {
		return Encode.forHtmlContent(unescapeFilterEntities(value));
	}

	private static String unescapeFilterEntities(String value) {
		if (value == null || value.indexOf('&') < 0) {
			return value;
		}

		// a single pass, so that "&amp;lt;" becomes "&lt;" (one level) and not "<"
		Matcher matcher = FILTER_ENTITIES.matcher(value);
		StringBuffer sb = new StringBuffer(value.length());
		while (matcher.find()) {
			String entity = matcher.group(1);
			String replacement = "lt".equals(entity) ? "<" : "gt".equals(entity) ? ">" : "&";
			matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(sb);
		return sb.toString();
	}
}
