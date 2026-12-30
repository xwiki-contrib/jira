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
package org.xwiki.contrib.jira.macro.internal.source;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.jdom2.Element;
import org.slf4j.Logger;
import org.xwiki.contrib.jira.config.JIRAServer;
import org.xwiki.contrib.jira.macro.JIRABadRequestException;
import org.xwiki.contrib.jira.macro.JIRAConnectionException;
import org.xwiki.contrib.jira.macro.JIRADataSource;
import org.xwiki.contrib.jira.macro.JIRAField;
import org.xwiki.contrib.jira.macro.JIRAMacroParameters;
import org.xwiki.contrib.jira.macro.internal.JIRAConnectorResolver;
import org.xwiki.rendering.macro.MacroExecutionException;

/**
 * Common implementation for JIRA Data Source that knowns how to execute a JQL query on a JIRA instance and retrieve the
 * list of matching JIRA issues.
 *
 * @version $Id$
 * @since 4.2M1
 */
public abstract class AbstractJIRADataSource implements JIRADataSource
{
    /**
     * The logger to use.
     */
    @Inject
    protected Logger logger;

    @Inject
    private JIRAServerResolver jiraServerResolver;

    @Inject
    private JIRAConnectorResolver connectorResolver;

    /**
     * @param items the issues, one XML element per issue
     * @return the issues, indexed by their key, in the same order
     */
    protected Map<String, Element> buildIssues(List<Element> items)
    {
        Map<String, Element> issues = new LinkedHashMap<>();
        for (Element item : items) {
            issues.put(item.getChildText(JIRAField.KEY.getId()), item);
        }
        return issues;
    }

    /**
     * @param jiraServer the JIRA Server definition to use
     * @param jqlQuery the JQL query to execute
     * @param maxCount the max number of issues to get
     * @return the matching JIRA issues, one XML element per issue
     * @throws MacroExecutionException if the JIRA issues cannot be retrieved
     * @throws JIRABadRequestException if the JIRA server refused the query
     */
    public List<Element> getIssues(JIRAServer jiraServer, String jqlQuery, int maxCount)
        throws MacroExecutionException, JIRABadRequestException
    {
        try {
            return this.connectorResolver.resolve(jiraServer).searchIssues(jiraServer, jqlQuery, maxCount);
        } catch (JIRABadRequestException e) {
            throw e;
        } catch (JIRAConnectionException e) {
            throw new MacroExecutionException(String.format("Failed to retrieve JIRA data from [%s] for JQL [%s]",
                jiraServer.getURL(), jqlQuery), e);
        }
    }

    /**
     * @param parameters the macro's parameters
     * @return the url to the JIRA instance (e.g. {@code http://jira.xwiki.org"})
     * @throws MacroExecutionException if no URL has been specified (either in the macro parameter or configuration)
     */
    protected JIRAServer getJIRAServer(JIRAMacroParameters parameters) throws MacroExecutionException
    {
        return this.jiraServerResolver.resolve(parameters);
    }

    /**
     * Ask the connector of the deployment type of the JIRA server for the current key of an issue.
     *
     * @param jiraServer the JIRA server to ask
     * @param issueKey a key under which the issue may have been listed, possibly an old one if the issue was moved
     * @return the current key of the issue, or {@code null} if it cannot be retrieved or if the connector can't tell
     * @see org.xwiki.contrib.jira.macro.JIRAConnector#getCurrentIssueKey(JIRAServer, String)
     */
    protected String getCurrentIssueKey(JIRAServer jiraServer, String issueKey)
    {
        try {
            String currentKey = this.connectorResolver.resolve(jiraServer).getCurrentIssueKey(jiraServer, issueKey);
            if (currentKey == null) {
                this.logger.debug("The connector of the JIRA deployment type [{}] can't tell the current key of JIRA "
                    + "issue [{}]", jiraServer.getDeploymentType(), issueKey);
            }
            return currentKey;
        } catch (JIRAConnectionException | MacroExecutionException e) {
            this.logger.warn("Failed to get the current key of JIRA issue [{}] from [{}]. Root cause: [{}]", issueKey,
                jiraServer.getURL(), ExceptionUtils.getRootCauseMessage(e));
            return null;
        }
    }
}
