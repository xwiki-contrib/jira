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
package org.xwiki.contrib.jira.config.internal;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.xwiki.bridge.event.ApplicationReadyEvent;
import org.xwiki.bridge.event.WikiReadyEvent;
import org.xwiki.component.annotation.Component;
import org.xwiki.component.namespace.NamespaceUtils;
import org.xwiki.contrib.jira.config.JIRAServer;
import org.xwiki.extension.job.internal.InstallJob;
import org.xwiki.job.event.JobFinishedEvent;
import org.xwiki.model.document.DocumentAuthors;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.LocalDocumentReference;
import org.xwiki.model.reference.WikiReference;
import org.xwiki.observation.AbstractEventListener;
import org.xwiki.observation.event.Event;
import org.xwiki.user.SuperAdminUserReference;

import com.xpn.xwiki.XWiki;
import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;

/**
 * Listener to handle migration of authentication in JIRA configuration.
 *
 * @version $Id$
 * @since 11.0.0
 */
@Singleton
@Component
@Named(JIRAConfigurationMigrator.HINT)
public class JIRAConfigurationMigrator extends AbstractEventListener
{
    /**
     * Main name of the listener.
     */
    public static final String HINT = "JIRAConfigurationMigrator";

    private static final String JIRA = "JIRA";

    private static final String PROPERTY_USERNAME = "username";

    private static final String PROPERTY_PASSWORD = "password";

    private static final String PROPERTY_ID = "id";

    private static final String PROPERTY_AUTHENTICATION_TYPE = "authenticationType";

    private static final String DOC_SAVE_MESSAGE =
        "JIRA basic auth configuration migrated to specific configuration page";

    private static final LocalDocumentReference MIGRATION_STATUS_DOCUMENT_REFERENCE =
        new LocalDocumentReference(JIRA, "JIRAConfigAuthMigration");

    @Inject
    private Provider<XWikiContext> contextProvider;

    @Inject
    private Logger logger;

    /**
     * Public constructor.
     */
    public JIRAConfigurationMigrator()
    {
        super(HINT, new ApplicationReadyEvent(), new WikiReadyEvent(), new JobFinishedEvent("install"));
    }

    @Override
    public void onEvent(Event event, Object source, Object data)
    {
        if (source instanceof InstallJob) {
            // The JobFinishedEvent event are always called with the context set to the main wiki, so we need to get
            // the wiki ID in a different way.
            for (String namespace : ((InstallJob) source).getRequest().getNamespaces()) {
                String wikiId = NamespaceUtils.toNamespace(namespace).getValue();
                migrate(wikiId);
            }
        } else {
            XWikiContext context = contextProvider.get();
            migrate(context.getWikiId());
        }
    }

    private void migrate(String wikiId)
    {
        XWikiContext context = contextProvider.get();
        XWiki xwiki = context.getWiki();
        WikiReference wikiReference = new WikiReference(wikiId);
        DocumentReference migrationDocumentRef =
            new DocumentReference(MIGRATION_STATUS_DOCUMENT_REFERENCE, wikiReference);

        try {
            checkAndFixRights(wikiReference);
        } catch (XWikiException e) {
            logger.error("Can't check or fix rights for JIRA server Basic Auth configuration for wiki ID [{}]",
                wikiId, e);
        }

        try {
            if (!xwiki.exists(migrationDocumentRef, context)) {
                logger.info("Running migration of JIRA configuration for wiki ID [{}]", wikiId);

                migrate(wikiId, wikiReference);

                // Juste create a single document to save the fact that we run the migration
                createMigrationStateDocument();
                logger.info("Migration done for wiki ID [{}]", wikiId);
            }
        } catch (XWikiException e) {
            logger.error("Can't handle migration of JIRA server configuration", e);
        }
    }

    /**
     * Check and fix rights if the creator and the author of the document is not superadmin.
     *
     * @param wikiReference the wiki reference to check.
     * @throws XWikiException in case something wrong happen.
     */
    private void checkAndFixRights(WikiReference wikiReference) throws XWikiException
    {
        XWikiContext context = contextProvider.get();
        XWiki xwiki = context.getWiki();
        DocumentReference basicAuthConfigRef =
            new DocumentReference(BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_CONFIG_REFERENCE, wikiReference);

        if (xwiki.exists(basicAuthConfigRef, context)) {
            XWikiDocument doc = xwiki.getDocument(basicAuthConfigRef, context);

            if (setSuperAdminAuthors(doc)) {
                xwiki.saveDocument(doc, "Set superadmin as creator and author", true, context);
            }
        }
    }

    private boolean setSuperAdminAuthors(XWikiDocument doc)
    {
        DocumentAuthors authors = doc.getAuthors();
        boolean changeAuthors = !SuperAdminUserReference.INSTANCE.equals(authors.getContentAuthor());
        if (changeAuthors) {
            authors.setCreator(SuperAdminUserReference.INSTANCE);
            authors.setContentAuthor(SuperAdminUserReference.INSTANCE);
            authors.setEffectiveMetadataAuthor(SuperAdminUserReference.INSTANCE);
            authors.setOriginalMetadataAuthor(SuperAdminUserReference.INSTANCE);
        }
        return changeAuthors;
    }

    private void migrate(String wikiId, WikiReference wikiReference)
        throws XWikiException
    {
        XWikiContext context = contextProvider.get();
        XWiki xwiki = context.getWiki();
        DocumentReference basicAuthConfigRef =
            new DocumentReference(BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_CONFIG_REFERENCE, wikiReference);
        XWikiDocument basicAuthDoc = xwiki.getDocument(basicAuthConfigRef, context).clone();
        DocumentReference jiraConfigReference = new DocumentReference(wikiId, JIRA, "JIRAConfig");
        if (!xwiki.exists(jiraConfigReference, context)) {
            // Avoid to create a new config if any config exit
            return;
        }
        XWikiDocument jiraServerDoc = xwiki.getDocument(jiraConfigReference, context).clone();
        List<BaseObject> jiraServerObjs =
            jiraServerDoc.getXObjects(new DocumentReference(wikiId, JIRA, "JIRAConfigClass"));

        basicAuthDoc.setHidden(true);

        setSuperAdminAuthors(basicAuthDoc);

        for (BaseObject obj : jiraServerObjs) {
            if (obj == null) {
                continue;
            }
            String serverId = obj.getStringValue(PROPERTY_ID);
            String username = obj.getStringValue(PROPERTY_USERNAME);
            String password = obj.getStringValue(PROPERTY_PASSWORD);

            obj.removeField(PROPERTY_USERNAME);
            obj.removeField(PROPERTY_PASSWORD);

            if (StringUtils.isEmpty(username)) {
                // server without authentication
                obj.setStringValue(PROPERTY_AUTHENTICATION_TYPE, JIRAServer.NO_AUTHENTICATION_TYPE);
            } else {
                obj.setStringValue(PROPERTY_AUTHENTICATION_TYPE,
                    BasicAuthJIRAAuthenticatorFactory.HINT);
                BaseObject basicAuthObj = basicAuthDoc
                    .newXObject(BasicAuthJIRAAuthenticatorFactory.BASIC_AUTH_DATA_CLASS_REFERENCE, context);
                basicAuthObj.setStringValue(PROPERTY_ID, serverId);
                basicAuthObj.setStringValue(PROPERTY_USERNAME, username);
                basicAuthObj.setStringValue(PROPERTY_PASSWORD, password);
            }
        }
        xwiki.saveDocument(basicAuthDoc, DOC_SAVE_MESSAGE, context);
        xwiki.saveDocument(jiraServerDoc, DOC_SAVE_MESSAGE, context);
    }

    private void createMigrationStateDocument()
        throws XWikiException
    {
        XWikiContext context = contextProvider.get();
        XWiki xwiki = context.getWiki();
        DocumentReference migrationDocumentRef =
            new DocumentReference(MIGRATION_STATUS_DOCUMENT_REFERENCE, new WikiReference(context.getWikiId()));

        XWikiDocument migrationStateDoc = xwiki.getDocument(migrationDocumentRef, context);
        migrationStateDoc.setHidden(true);
        migrationStateDoc.setContent(
            "Dummy document to store the fact that the JIRA configuration migration was executed. "
                + "This document avoid to execute again the migration");
        DocumentAuthors authors = migrationStateDoc.getAuthors();
        authors.setContentAuthor(SuperAdminUserReference.INSTANCE);
        authors.setEffectiveMetadataAuthor(SuperAdminUserReference.INSTANCE);
        authors.setOriginalMetadataAuthor(SuperAdminUserReference.INSTANCE);
        xwiki.saveDocument(migrationStateDoc, context);
    }
}
