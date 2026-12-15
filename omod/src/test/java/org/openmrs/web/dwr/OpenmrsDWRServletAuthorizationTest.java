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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openmrs.api.context.Context;
import org.openmrs.hl7.Hl7InArchivesMigrateThread;
import org.openmrs.web.test.BaseModuleWebContextSensitiveTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletConfig;
import org.springframework.mock.web.MockServletContext;

/**
 * Sends real DWR plain-call requests through {@link OpenmrsDWRServlet} to check that
 * {@link org.openmrs.web.security.RequirePrivilege} is enforced on the method DWR actually invokes.
 * DWR takes the script and method from the request body ({@code cN-scriptName},
 * {@code cN-methodName}), not the URL, so these tests deliberately use URLs that name some other
 * method, or none at all.
 */
public class OpenmrsDWRServletAuthorizationTest extends BaseModuleWebContextSensitiveTest {
	
	private static final String LIMITED_USER_DATASET = "org/openmrs/web/controller/hl7/include/HL7SourceFormControllerTest.xml";
	
	private OpenmrsDWRServlet servlet;
	
	@Before
	public void initServlet() throws Exception {
		File webappRoot = Files.createTempDirectory("dwr-webapp").toFile();
		File webInf = new File(webappRoot, "WEB-INF");
		webInf.mkdirs();
		String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<dwr>\n  <allow>\n"
		        + "    <create creator=\"new\" javascript=\"JDate\">\n"
		        + "      <param name=\"class\" value=\"java.util.Date\"/>\n" + "    </create>\n"
		        + "    <create creator=\"new\" javascript=\"DWRHL7Service\">\n"
		        + "      <param name=\"class\" value=\"org.openmrs.web.dwr.DWRHL7Service\"/>\n"
		        + "      <include method=\"startHl7ArchiveMigration\"/>\n"
		        + "      <include method=\"getMigrationStatus\"/>\n" + "    </create>\n"
		        + "    <create creator=\"new\" javascript=\"DWRAdministrationService\">\n"
		        + "      <param name=\"class\" value=\"org.openmrs.web.dwr.DWRAdministrationService\"/>\n"
		        + "    </create>\n  </allow>\n</dwr>\n";
		Files.write(new File(webInf, "dwr-modules.xml").toPath(), xml.getBytes(StandardCharsets.UTF_8));
		
		MockServletContext servletContext = new MockServletContext("file:" + webappRoot.getAbsolutePath());
		servlet = new OpenmrsDWRServlet();
		servlet.init(new MockServletConfig(servletContext, "dwr-invoker"));
	}
	
	@After
	public void resetMigrationState() {
		try {
			Hl7InArchivesMigrateThread.stopMigration();
		}
		catch (Exception ignore) {}
		Hl7InArchivesMigrateThread.setActive(false);
		DWRHL7Service.setHl7MigrationThread(null);
	}
	
	@Test
	public void shouldDenyUserWithoutPrivilegeWhenUrlHasNoDwrSuffix() throws Exception {
		executeDataSet(LIMITED_USER_DATASET);
		Context.logout();
		Context.authenticate("limiteduser", "test");
		
		String reply = post("x", "callCount=1\n" + call(0, "DWRHL7Service", "startHl7ArchiveMigration", "number:30"));
		
		assertDenied(reply, 0);
		assertFalse("migration must not start for an unprivileged caller", Hl7InArchivesMigrateThread.isActive());
	}
	
	@Test
	public void shouldDenyUserWithoutPrivilegeWhenUrlNamesADifferentMethod() throws Exception {
		executeDataSet(LIMITED_USER_DATASET);
		Context.logout();
		Context.authenticate("limiteduser", "test");
		
		String reply = post("JDate.getTime.dwr",
		    "callCount=2\n" + call(0, "JDate", "getTime")
		            + call(1, "DWRHL7Service", "startHl7ArchiveMigration", "number:30"));
		
		assertDenied(reply, 1);
		assertFalse("migration must not start for an unprivileged caller", Hl7InArchivesMigrateThread.isActive());
	}
	
	@Test
	public void shouldDenyUnauthenticatedCaller() throws Exception {
		Context.logout();
		
		String reply = post("x", "callCount=1\n" + call(0, "DWRHL7Service", "getMigrationStatus"));
		
		assertDenied(reply, 0);
	}
	
	@Test
	public void shouldAllowUserWithPrivilege() throws Exception {
		Context.authenticate("admin", "test");
		
		String reply = post("DWRHL7Service.getMigrationStatus.dwr",
		    "callCount=1\n" + call(0, "DWRHL7Service", "getMigrationStatus"));
		
		assertThat(reply, containsString("dwr.engine._remoteHandleCallback('0','0',"));
		assertThat(reply, containsString("numberMigrated"));
	}
	
	@Test
	public void shouldAllowUnannotatedMethodForUnauthenticatedCaller() throws Exception {
		Context.logout();
		
		String reply = post("JDate.getTime.dwr", "callCount=1\n" + call(0, "JDate", "getTime"));
		
		assertThat(reply, containsString("dwr.engine._remoteHandleCallback('0','0',"));
	}
	
	@Test
	public void shouldStillEnforceIncludeRulesForPrivilegedUser() throws Exception {
		Context.authenticate("admin", "test");
		
		String reply = post("x", "callCount=1\n" + call(0, "DWRHL7Service", "stopHl7ArchiveMigration"));
		
		assertDenied(reply, 0);
	}
	
	/**
	 * On Platform 2.0.0 core's {@code AdministrationService.getGlobalProperty(String)} has no
	 * {@code @Authorized}, so the DWR boundary is the only thing stopping anonymous reads.
	 */
	@Test
	public void shouldDenyUnauthenticatedCallerReadingAGlobalProperty() throws Exception {
		Context.authenticate("admin", "test");
		String value = Context.getAdministrationService().getGlobalProperty("locale.allowed.list");
		assertNotNull(value);
		Context.logout();
		
		String reply = post("x",
		    "callCount=1\n" + call(0, "DWRAdministrationService", "getGlobalProperty", "string:locale.allowed.list"));
		
		assertDenied(reply, 0);
		assertThat(reply, not(containsString(value)));
	}
	
	@Test
	public void shouldDenyUserWithoutPrivilegeSettingAGlobalProperty() throws Exception {
		executeDataSet(LIMITED_USER_DATASET);
		String original = Context.getAdministrationService().getGlobalProperty("locale.allowed.list");
		Context.logout();
		Context.authenticate("limiteduser", "test");
		
		String reply = post(
		    "x",
		    "callCount=1\n"
		            + call(0, "DWRAdministrationService", "setGlobalProperty", "string:locale.allowed.list", "string:xx"));
		
		assertDenied(reply, 0);
		Context.logout();
		Context.authenticate("admin", "test");
		assertEquals(original, Context.getAdministrationService().getGlobalProperty("locale.allowed.list"));
	}
	
	@Test
	public void shouldAllowUserWithPrivilegeToReadAGlobalProperty() throws Exception {
		Context.authenticate("admin", "test");
		String value = Context.getAdministrationService().getGlobalProperty("locale.allowed.list");
		
		String reply = post("x",
		    "callCount=1\n" + call(0, "DWRAdministrationService", "getGlobalProperty", "string:locale.allowed.list"));
		
		assertThat(reply, containsString("dwr.engine._remoteHandleCallback('0','0',\"" + value + "\")"));
	}
	
	private static String call(int index, String script, String method, String... params) {
		StringBuilder sb = new StringBuilder();
		sb.append("c").append(index).append("-scriptName=").append(script).append('\n');
		sb.append("c").append(index).append("-methodName=").append(method).append('\n');
		sb.append("c").append(index).append("-id=").append(index).append('\n');
		for (int i = 0; i < params.length; i++) {
			sb.append("c").append(index).append("-param").append(i).append('=').append(params[i]).append('\n');
		}
		return sb.toString();
	}
	
	private String post(String urlTail, String calls) throws Exception {
		String body = calls + "batchId=0\npage=/openmrs/index.htm\nhttpSessionId=\nscriptSessionId=\n";
		MockHttpServletRequest request = new MockHttpServletRequest("POST",
		        "/openmrs/ms/legacyui/dwr-invoker/call/plaincall/" + urlTail);
		request.setContextPath("/openmrs");
		request.setServletPath("/ms");
		request.setPathInfo("/legacyui/dwr-invoker/call/plaincall/" + urlTail);
		request.setContentType("text/plain");
		request.setContent(body.getBytes(StandardCharsets.UTF_8));
		MockHttpServletResponse response = new MockHttpServletResponse();
		servlet.service(request, response);
		return response.getContentAsString();
	}
	
	/** A denied call fails the whole batch, so DWR reports a batch exception, not a per-call one. */
	private static void assertDenied(String reply, int callIndex) {
		assertThat(reply, not(containsString("dwr.engine._remoteHandleCallback('0','" + callIndex + "',")));
		assertThat(reply, containsString("dwr.engine._remoteHandleBatchException({ name:'java.lang.SecurityException'"));
	}
}
