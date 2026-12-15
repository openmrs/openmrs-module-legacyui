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

import java.lang.reflect.Method;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.openmrs.api.context.Context;
import org.openmrs.api.context.UserContext;
import org.directwebremoting.extend.Creator;
import org.directwebremoting.impl.DefaultAccessControl;
import org.openmrs.web.security.RequirePrivilege;

/**
 * DWR {@link org.directwebremoting.extend.AccessControl} that enforces {@link RequirePrivilege} on
 * every DWR method call, for every module's DWR scripts. DWR consults it for each call in a batch,
 * after it has resolved the {@link Method} it is about to invoke from the request body, so the
 * check applies to exactly what runs regardless of the request URL.
 * <p>
 * DWR's own {@code <include>}/{@code <exclude>}/{@code <auth>} rules from {@code dwr.xml} are
 * checked first, as in {@link DefaultAccessControl}.
 * <p>
 * Methods without {@link RequirePrivilege} are allowed, even for unauthenticated callers. Most
 * delegate to services that enforce their own {@code @Authorized} privileges, and some must be
 * callable before login.
 * <p>
 * A denial throws {@link SecurityException}, which DWR returns to the page as an exception reply
 * for that call (handled by the caller's {@code errorHandler}) rather than as an HTTP error status.
 */
public class RequirePrivilegeAccessControl extends DefaultAccessControl {
	
	private static final Log log = LogFactory.getLog(RequirePrivilegeAccessControl.class);
	
	@Override
	public void assertExecutionIsPossible(Creator creator, String scriptName, Method method) throws SecurityException {
		super.assertExecutionIsPossible(creator, scriptName, method);
		
		RequirePrivilege annotation = method.getAnnotation(RequirePrivilege.class);
		if (annotation == null) {
			return;
		}
		
		String scriptMethod = scriptName + "." + method.getName();
		UserContext userContext = Context.getUserContext();
		if (userContext == null || !userContext.isAuthenticated()) {
			throw new SecurityException("Authentication required to invoke " + scriptMethod);
		}
		
		if (!hasRequiredPrivileges(userContext, annotation)) {
			log.warn("User '" + userContext.getAuthenticatedUser() + "' attempted to invoke DWR method " + scriptMethod
			        + " without required privilege(s): " + String.join(",", annotation.value()));
			throw new SecurityException("Insufficient privileges for " + scriptMethod);
		}
	}
	
	private static boolean hasRequiredPrivileges(UserContext userContext, RequirePrivilege annotation) {
		String[] privileges = annotation.value();
		if (privileges.length == 0) {
			return true;
		}
		if (annotation.requireAll()) {
			for (String privilege : privileges) {
				String trimmed = privilege.trim();
				if (!trimmed.isEmpty() && !userContext.hasPrivilege(trimmed)) {
					return false;
				}
			}
			return true;
		}
		for (String privilege : privileges) {
			String trimmed = privilege.trim();
			if (!trimmed.isEmpty() && userContext.hasPrivilege(trimmed)) {
				return true;
			}
		}
		return false;
	}
}
