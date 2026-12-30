/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package org.xwiki.contrib.jira.macro;

import java.util.HashMap;
import java.util.Map;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.runner.RunWith;
import org.xwiki.contrib.jira.config.JIRAConfiguration;
import org.xwiki.contrib.jira.config.JIRAServer;
import org.xwiki.contrib.jira.config.internal.BasicAuthJIRAAuthenticator;
import org.xwiki.rendering.test.integration.RenderingTestSuite;
import org.xwiki.test.annotation.AllComponents;
import org.xwiki.test.mockito.MockitoComponentManager;

import com.github.tomakehurst.wiremock.WireMockServer;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static org.mockito.Mockito.when;

/**
 * Run all tests found in {@code *.test} files located in the classpath. These {@code *.test} files must follow the
 * conventions described in {@link org.xwiki.rendering.test.integration.TestDataParser}.
 *
 * @version $Id$
 * @since 4.2M1
 */
@RunWith(RenderingTestSuite.class)
@AllComponents
public class IntegrationTests
{
    private static WireMockServer server;

    @BeforeClass
    public static void setUp()
    {
        // Simulate a fake JIRA instance using WireMock
        server = new WireMockServer(8889);
        server.start();

        // Default answer for testingrequesting a non-existing JIRA issue
        server.stubFor(get(urlMatching(
            "\\/sr\\/jira.issueviews:searchrequest-xml\\/temp\\/SearchRequest\\.xml\\?jqlQuery=.*NOTEXISTING.*"))
            .willReturn(aResponse()
                .withStatus(400)
                .withHeader("Content-Type", "text/html")
                .withBodyFile("notfound.html")));

        // Default answer when no authentication is required
        server.stubFor(get(urlMatching(
            "\\/sr\\/jira.issueviews:searchrequest-xml\\/temp\\/SearchRequest\\.xml\\?jqlQuery=.*XWIKI-1000.*"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "text/xml")
                .withBodyFile("input.xml")));

        // Default answer when authentication is required
        server.stubFor(get(urlMatching(
            "\\/auth\\/sr\\/jira.issueviews:searchrequest-xml\\/temp\\/SearchRequest\\.xml\\?jqlQuery=.*"))
            .withBasicAuth("username", "password")
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "text/xml")
                .withBodyFile("input.xml")));

        // Answers for a list of moved issues: JIRA returns them under their new key, and gives their current key.
        server.stubFor(get(urlMatching(
            "\\/sr\\/jira.issueviews:searchrequest-xml\\/temp\\/SearchRequest\\.xml\\?jqlQuery=.*OLD-2.*"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "text/xml")
                .withBodyFile("moved.xml")));
        server.stubFor(get(urlEqualTo("/rest/api/2/issue/OLD-1?fields=key"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"id\": \"14233\", \"key\": \"XWIKI-1000\"}")));
        server.stubFor(get(urlEqualTo("/rest/api/2/issue/OLD-2?fields=key"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"id\": \"14234\", \"key\": \"XWIKI-1001\"}")));
    }

    @RenderingTestSuite.Initialized
    public void initialize(MockitoComponentManager componentManager) throws Exception
    {
        // Register various JIRAServer configurations:
        // - one with authentication
        // - one without authentication
        JIRAConfiguration configuration = componentManager.registerMockComponent(JIRAConfiguration.class);
        Map<String, JIRAServer> servers = new HashMap<>();
        JIRAServer server1 = new JIRAServer("http://localhost:8889", "id");
        servers.put("jira-noauth", server1);
        JIRAServer server2 =
            new JIRAServer("http://localhost:8889/auth", "id", new BasicAuthJIRAAuthenticator("username", "password"));
        servers.put("jira-auth", server2);
        // A server of another deployment type, whose data come from the connector registered for that type
        JIRAServer server3 = new JIRAServer("http://jira.cloud.invalid", "jira-cloud", null, "cloud");
        servers.put("jira-cloud", server3);
        componentManager.registerComponent(JIRAConnector.class, "cloud", new TestCloudJIRAConnector());
        when(configuration.getJIRAServers()).thenReturn(servers);
    }

    @AfterClass
    public static void tearDown()
    {
        server.stop();
    }
}
