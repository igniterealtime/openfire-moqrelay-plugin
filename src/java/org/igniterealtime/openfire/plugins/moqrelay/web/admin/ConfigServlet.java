/*
 * Copyright (C) 2025 Ignite Realtime Foundation. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.igniterealtime.openfire.plugins.moqrelay.web.admin;

import org.igniterealtime.openfire.plugins.moqrelay.MoQWebServer;
import org.igniterealtime.openfire.plugins.moqrelay.web.AuthFilter;
import org.jivesoftware.openfire.XMPPServer;
import org.jivesoftware.openfire.cluster.ClusterManager;
import org.jivesoftware.util.CookieUtils;
import org.jivesoftware.util.ParamUtils;
import org.jivesoftware.util.StringUtils;
import org.jivesoftware.util.WebManager;
import org.json.JSONObject;

import javax.servlet.ServletException;
import javax.servlet.http.*;
import java.io.IOException;
import java.io.Writer;
import java.util.HashMap;
import java.util.Map;

/**
 * A servlet that responds with very basic health information (as a JSON structure) for the Openfire instance.
 *
 * @author Guus der Kinderen, guus@goodbytes.nl
 */
public class ConfigServlet extends HttpServlet
{
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException
    {
        setDefaultAttributes(request, response);

        request.getRequestDispatcher("config-page.jsp").forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException
    {
        final Map<String, Object> errors = new HashMap<>();
        request.setAttribute("errors", errors);

        // Place both current configuration, overridden with user-provided data, back on the request (so that
        // the end-user may correct data that does not validate properly).
        setDefaultAttributes(request, response);
        setUserProvidedAttributes(request, response);

		// TODO - validate
		
        // Update the audit log.
        final WebManager webManager = new WebManager();
        webManager.init(request, response, request.getSession(), request.getServletContext());
        //webManager.logEvent("Updated Broadcast Box configuration.", String.format("Port: %d, Secure port: %d, AuthType: %s", port, secureport, authType));

        // Redirect to show the 'success' page.
        response.sendRedirect("config.jsp?success=true");
    }

    /**
     * Sets attributes that reflect the current configuration.
     */
    protected void setDefaultAttributes(HttpServletRequest request, HttpServletResponse response)
    {

    }

    /**
     * Sets attributes that reflect configuration that was provided by POSTed parameters (in case it has validation
     * errors the end-user should see the data that it entered, and be allowed to correct it).
     */
    protected void setUserProvidedAttributes(HttpServletRequest request, HttpServletResponse response)
    {

    }
}
