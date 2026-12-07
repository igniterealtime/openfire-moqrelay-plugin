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
package org.igniterealtime.openfire.plugins.moqrelay;

import org.eclipse.jetty.ee8.webapp.WebAppContext;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.server.*;
import org.eclipse.jetty.server.handler.ContextHandlerCollection;
import org.eclipse.jetty.server.handler.DefaultHandler;
import org.eclipse.jetty.util.resource.ResourceFactory;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.eclipse.jetty.util.thread.QueuedThreadPool;

import org.igniterealtime.openfire.plugins.moqrelay.web.AuthFilter;
import org.jivesoftware.admin.ContentSecurityPolicyFilter;
import org.jivesoftware.openfire.ConnectionManager;
import org.jivesoftware.openfire.XMPPServer;
import org.jivesoftware.openfire.http.HttpBindManager;
import org.jivesoftware.openfire.container.Plugin;
import org.jivesoftware.openfire.container.PluginManager;
import org.jivesoftware.openfire.keystore.CertificateStore;
import org.jivesoftware.openfire.keystore.IdentityStore;
import org.jivesoftware.openfire.spi.ConnectionConfiguration;
import org.jivesoftware.openfire.spi.ConnectionType;
import org.jivesoftware.openfire.spi.EncryptionArtifactFactory;
import org.jivesoftware.util.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nonnull;
import java.net.URL;
import java.nio.file.Path;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.*;
import java.util.Collections;
import java.util.TimerTask;

import de.mxro.process.*;
import de.mxro.process.internal.*;
import org.jitsi.util.OSUtils;

/**
 * The embedded webserver that implements a moq-relay service.
 *
 */
public class MoQWebServer implements ProcessListener  {
    private static final Logger Log = LoggerFactory.getLogger(MoQWebServer.class);

    private static boolean IS_RESTART_NEEDED = false;
    private XProcess moqRelayThread = null;
    private String moqRelayExePath = null;
    private String moqRelayHomePath = null;

    private WebAppContext jspService;	
    private final File webappDir;
    private CertificateEventListener certificateListener;	

    /**
     * A quick&dirty solution that causes the webserver to restart after a (potentially set of) configuration change
     * have been applied.
     *
     * The delay that's introduced intends to reduce the amount of restarts that occur when multiple configuration
     * changes are applied at once.
     */
    private synchronized static void SCHEDULE_RESTART()
    {
        if (!IS_RESTART_NEEDED) {
            IS_RESTART_NEEDED = true;
            TaskEngine.getInstance().schedule(new TimerTask() {
                @Override
                public void run() {
                    // TODO instead of restarting the entire plugin, consider restarting just the embedded webserver.
                    Log.info("Restarting web server to apply changes...");
                    final PluginManager pluginManager = XMPPServer.getInstance().getPluginManager();
                    final Plugin plugin = pluginManager.getPluginByName(MoQRelayPlugin.PLUGIN_NAME).orElse(null);
                    pluginManager.reloadPlugin(pluginManager.getCanonicalName(plugin));
                }
            }, Duration.ofSeconds(5));
        }
    }
	
    public static final SystemProperty<Boolean> MOQ_RELAY_WEBSERVER_ENABLED = SystemProperty.Builder.ofType(Boolean.class)
        .setKey("moqrelay.webserver.enabled")
        .setDynamic(true)
        .setDefaultValue(true)
        .addListener(v-> MoQWebServer.SCHEDULE_RESTART())
        .setPlugin(MoQRelayPlugin.PLUGIN_NAME)
        .build();


    //-------------------------------------------------------
    //
    //  Main
    //
    //-------------------------------------------------------
	
    public MoQWebServer(@Nonnull final File webappDir) {
        this.webappDir = webappDir;
    }

    protected synchronized void startup() {
        IS_RESTART_NEEDED = false;

        // Add listener for certificate events
        certificateListener = new CertificateListener();
        CertificateManager.addListener(certificateListener);
		
        try {
			checkNatives();
			createWebAppContext();
			MoQCertExtractor.exportCertsForMoq(new File(moqRelayHomePath));
			startRustProcesses();			
		}
        catch (Exception e) {
            Log.warn("Error starting MoQ Relay", e);
        }				
    }

    protected void shutdown() {
        // Remove listener for certificate events
        if (certificateListener != null) {
            CertificateManager.removeListener(certificateListener);
        }
        try {
            if (moqRelayThread != null) moqRelayThread.destory();
            if (jspService != null) HttpBindManager.getInstance().removeJettyHandler(jspService);	
			
        }
        catch (Exception e) {
            Log.warn("Error stopping MoQ Relay", e);
        }
    }

    public void restart() {
        try {
            shutdown();
            startup();
        }
        catch (Exception e) {
            Log.error("An exception occurred while restarting the webserver that is used for Broadcast Box", e);
        }
    }
	
    private void createWebAppContext()  {
        jspService = new WebAppContext(null, webappDir.getAbsolutePath() + File.separator + "classes" + File.separator + "web",  "/moq-relay");
        jspService.setClassLoader(this.getClass().getClassLoader());
        jspService.getMimeTypes().addMimeMapping("wasm", "application/wasm");

        HttpBindManager.getInstance().addJettyHandler(jspService);
	}		
	
    private static class CertificateListener implements CertificateEventListener {
        @Override
        public void storeContentChanged( CertificateStore store )
        {
            Log.info("Scheduling restart of webserver. Certificate changes detected.");
            IS_RESTART_NEEDED = true;
        }
    }

    //-------------------------------------------------------
    //
    //  Process Listener
    //
    //-------------------------------------------------------

    public void onOutputLine(final String line)     {
        Log.debug("onOutputLine " + line);
    }

    public void onProcessQuit(int code)     {
        Log.debug("onProcessQuit " + code);
    }

    public void onOutputClosed() {
        Log.error("onOutputClosed");
    }

    public void onErrorLine(final String line)     {
        Log.debug(line);
    }

    public void onError(final Throwable t)     {
        Log.error("Thread error", t);
    }

    private void startRustProcesses()     {
        boolean moqRelayEnabled = MOQ_RELAY_WEBSERVER_ENABLED.getValue();

        if (moqRelayExePath != null && moqRelayEnabled)	{			
 			moqRelayThread = Spawn.startProcess(moqRelayExePath + " config.toml", new File(moqRelayHomePath), this);	
            Log.info("MoQ Relay enabled " + moqRelayExePath);

        } else {
            Log.info("MoQ Relay disabled");
        }
    }

    private void checkNatives()     {
        try
        {
            moqRelayHomePath = webappDir.getAbsolutePath() + File.separator + "classes" + File.separator + "app";

            if(OSUtils.IS_LINUX64)
            {
                moqRelayHomePath = moqRelayHomePath + File.separator + "linux";
                moqRelayExePath = moqRelayHomePath + File.separator + "moq-relay";
                makeFileExecutable(moqRelayExePath);
            }
            else 
				
			if(OSUtils.IS_WINDOWS64)
            {
                moqRelayHomePath = moqRelayHomePath + File.separator + "win";
                moqRelayExePath = moqRelayHomePath + File.separator + "moq-relay.exe";
                makeFileExecutable(moqRelayExePath);				

            }			
            else 
				
			if(OSUtils.IS_MAC64)
            {
                moqRelayHomePath = moqRelayHomePath + File.separator + "macos";
                moqRelayExePath = moqRelayHomePath + File.separator + "moq-relay";
                makeFileExecutable(moqRelayExePath);				

            } else {
                Log.error("checkNatives unknown OS " + webappDir.getAbsolutePath());
                return;
            }
        }
        catch (Exception e)
        {
            Log.error("checkNatives error", e);
        }
    }

    private void makeFileExecutable(String path)     {
        File file = new File(path);
        file.setReadable(true, true);
        file.setWritable(true, true);
        file.setExecutable(true, true);
        Log.debug("checkNatives moqRelay executable path " + path);
    }

}
