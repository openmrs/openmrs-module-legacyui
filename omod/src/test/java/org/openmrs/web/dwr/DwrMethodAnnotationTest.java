/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. OpenMRS is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) OpenMRS Inc. OpenMRS is a registered trademark and the OpenMRS
 * graphic logo is a trademark of OpenMRS Inc.
 */
package org.openmrs.web.dwr;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.openmrs.web.security.RequirePrivilege;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * {@link RequirePrivilegeAccessControl} allows DWR methods that lack {@link RequirePrivilege}, so
 * this checks that every method legacyui exposes through DWR in {@code config.xml} declares one.
 */
public class DwrMethodAnnotationTest {

	@Test
	public void everyDwrMethodDeclaredInConfigXmlShouldHaveRequirePrivilege() throws Exception {
		Document doc;
		try (InputStream in = getClass().getClassLoader().getResourceAsStream("config.xml")) {
			assertNotNull(in, "config.xml must be on the test classpath");
			DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
			dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
			doc = dbf.newDocumentBuilder().parse(in);
		}

		List<String> unannotated = new ArrayList<>();
		NodeList creates = doc.getElementsByTagName("create");
		for (int i = 0; i < creates.getLength(); i++) {
			Element create = (Element) creates.item(i);
			String className = classParam(create);
			NodeList includes = create.getElementsByTagName("include");
			if (className == null || includes.getLength() == 0) {
				// e.g. JDate (java.util.Date), which is not legacyui's own code
				continue;
			}
			Class<?> dwrClass = Class.forName(className);
			for (int j = 0; j < includes.getLength(); j++) {
				String methodName = ((Element) includes.item(j)).getAttribute("method");
				if (!hasAnnotatedMethod(dwrClass, methodName)) {
					unannotated.add(create.getAttribute("javascript") + "." + methodName);
				}
			}
		}

		assertTrue(unannotated.isEmpty(), "DWR methods without @RequirePrivilege: " + unannotated);
	}

	private static String classParam(Element create) {
		NodeList params = create.getElementsByTagName("param");
		for (int i = 0; i < params.getLength(); i++) {
			Element param = (Element) params.item(i);
			if ("class".equals(param.getAttribute("name"))) {
				return param.getAttribute("value");
			}
		}
		return null;
	}

	/** Every overload must be annotated, since DWR picks one by argument count at call time. */
	private static boolean hasAnnotatedMethod(Class<?> dwrClass, String methodName) {
		boolean found = false;
		for (Method method : dwrClass.getMethods()) {
			if (method.getName().equals(methodName)) {
				if (method.getAnnotation(RequirePrivilege.class) == null) {
					return false;
				}
				found = true;
			}
		}
		return found;
	}
}
