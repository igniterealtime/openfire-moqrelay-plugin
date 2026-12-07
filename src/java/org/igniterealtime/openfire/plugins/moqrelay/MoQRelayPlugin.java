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

import org.jivesoftware.openfire.container.Plugin;
import org.jivesoftware.openfire.container.PluginManager;

import java.io.File;

/**
 * An Openfire plugin that can broadcast audio/video/screen-share with low latency.
 *
 */
public class MoQRelayPlugin implements Plugin {

    public static final String PLUGIN_NAME = "MoQ Relay";

    /**
     * The embedded webserver that processes HTTP responses.
     */
    private MoQWebServer moqWebServer;

    @Override
    public void initializePlugin(PluginManager pluginManager, File pluginDirectory)
    {
        moqWebServer = new MoQWebServer(pluginDirectory);
        moqWebServer.startup();
    }

    @Override
    public void destroyPlugin() {
        if (moqWebServer != null) {
            moqWebServer.shutdown();
        }
    }
}
