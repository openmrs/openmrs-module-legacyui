/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. OpenMRS is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) OpenMRS Inc. OpenMRS is a registered trademark and the OpenMRS
 * graphic logo is a trademark of OpenMRS Inc.
 */
package org.openmrs.web.controller;

import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.openmrs.test.Verifies;
import org.openmrs.web.WebConstants;
import org.openmrs.web.test.jupiter.BaseModuleWebContextSensitiveTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.ModelAndView;

/**
 * Tests methods on the {@link PortletController} class
 */
public class PortletControllerTest extends BaseModuleWebContextSensitiveTest {
	
	/**
	 * Convenience method to get the "model" from the controller's handleRequest method
	 * 
	 * @param patientId the patient id to fetch
	 * @return the Map from string to object of everything in the generated "model"
	 * @throws Exception
	 */
	private Map<String, Object> getModelFromController(Integer patientId) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "");
		HttpServletResponse response = new MockHttpServletResponse();
		
		request.setAttribute("jakarta.servlet.include.servlet_path", "testPortlet");
		request.setAttribute("org.openmrs.portlet.parameters", new HashMap());
		request.setAttribute("org.openmrs.portlet.patientId", patientId);

		ModelAndView modelAndView = new PortletController().handleRequest(request, response);

		return (Map<String, Object>) modelAndView.getModel().get("model");
	}

	/**
	 * In the default (non-distributed) mode the model is cached on the session keyed by the top-level
	 * request id, so one page render shares it across its portlet includes (the session survives the
	 * dispatcher's per-include attribute cleanup, which a request attribute would not). The previous
	 * portlet's parameters are cleared before the next portlet adds its own.
	 *
	 * @see PortletController#handleRequest(HttpServletRequest,HttpServletResponse)
	 */
	@Test
	public void handleRequest_shouldCacheTheModelOnTheSessionAcrossIncludesWhenNotDistributed() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "");
		HttpServletResponse response = new MockHttpServletResponse();
		request.setAttribute(WebConstants.INIT_REQ_UNIQUE_ID, "render-1");

		Map<String, Object> firstParams = new HashMap<String, Object>();
		firstParams.put("alpha", "1");
		request.setAttribute("jakarta.servlet.include.servlet_path", "firstPortlet");
		request.setAttribute("org.openmrs.portlet.parameters", firstParams);
		new PortletController().handleRequest(request, response);

		Map<String, Object> firstModel = (Map<String, Object>) request.getSession()
		        .getAttribute(WebConstants.OPENMRS_PORTLET_CACHED_MODEL);
		Assertions.assertNotNull(firstModel, "the model must be cached on the session in the default mode");
		Assertions.assertEquals("1", firstModel.get("alpha"));
		Assertions.assertNull(request.getAttribute(WebConstants.OPENMRS_PORTLET_CACHED_MODEL),
		    "the model must not be a request attribute");

		// a second portlet include in the same render (same request id, same session) reuses the model
		Map<String, Object> secondParams = new HashMap<String, Object>();
		secondParams.put("beta", "2");
		request.setAttribute("jakarta.servlet.include.servlet_path", "secondPortlet");
		request.setAttribute("org.openmrs.portlet.parameters", secondParams);
		new PortletController().handleRequest(request, response);

		Map<String, Object> secondModel = (Map<String, Object>) request.getSession()
		        .getAttribute(WebConstants.OPENMRS_PORTLET_CACHED_MODEL);
		Assertions.assertSame(firstModel, secondModel, "the model must be reused across includes in one render");
		Assertions.assertNull(secondModel.get("alpha"), "the previous portlet's parameters must be cleared");
		Assertions.assertEquals("2", secondModel.get("beta"));
	}

	/**
	 * With the opt-in distributed HTTP session (openmrs-core TRUNK-6415) the whole session is serialized
	 * and replicated, so the non-serializable portlet model must not be stored on it; the portlet still
	 * gets a working model.
	 *
	 * @see PortletController#handleRequest(HttpServletRequest,HttpServletResponse)
	 */
	@Test
	public void handleRequest_shouldNotStoreTheModelOnTheSessionWhenDistributed() throws Exception {
		System.setProperty("session.distributed", "true");
		try {
			MockHttpServletRequest request = new MockHttpServletRequest("GET", "");
			HttpServletResponse response = new MockHttpServletResponse();
			request.setAttribute("jakarta.servlet.include.servlet_path", "testPortlet");
			request.setAttribute("org.openmrs.portlet.parameters", new HashMap());

			ModelAndView modelAndView = new PortletController().handleRequest(request, response);

			Assertions.assertNotNull(modelAndView.getModel().get("model"), "the portlet must still get a model");
			Assertions.assertNull(request.getSession().getAttribute(WebConstants.OPENMRS_PORTLET_CACHED_MODEL),
			    "the model must not be stored on the replicated session");
		}
		finally {
			System.clearProperty("session.distributed");
		}
	}
	
	/**
	 * @see PortletController#handleRequest(HttpServletRequest,HttpServletResponse)
	 */
	@Test
	@Verifies(value = "should calculate bmi into patientBmiAsString", method = "handleRequest(HttpServletRequest,HttpServletResponse)")
	public void handleRequest_shouldCalculateBmiIntoPatientBmiAsString() throws Exception {
		executeDataSet("org/openmrs/web/controller/include/PortletControllerTest-bmi.xml");
		Map<String, Object> modelmap = getModelFromController(7);
		Assertions.assertEquals("61.7", modelmap.get("patientBmiAsString"));
	}
	
	/**
	 * @see PortletController#handleRequest(HttpServletRequest,HttpServletResponse)
	 */
	@Test
	@Verifies(value = "should not fail with empty height and weight properties", method = "handleRequest(HttpServletRequest,HttpServletResponse)")
	public void handleRequest_shouldNotFailWithEmptyHeightAndWeightProperties() throws Exception {
		Map<String, Object> modelmap = getModelFromController(7);
		Assertions.assertEquals("?", modelmap.get("patientBmiAsString"));
	}
}
