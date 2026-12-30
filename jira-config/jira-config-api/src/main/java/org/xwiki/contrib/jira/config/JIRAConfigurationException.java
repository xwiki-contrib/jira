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
package org.xwiki.contrib.jira.config;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.xwiki.stability.Unstable;

/**
 * Raised when the JIRA configuration can't be changed.
 *
 * @version $Id$
 * @since 11.2.0
 */
@Unstable
public class JIRAConfigurationException extends Exception
{
    /**
     * Serialization identifier.
     */
    private static final long serialVersionUID = 1L;

    private final String translationKey;

    private final transient List<Object> translationParameters;

    /**
     * @param message the detail message
     */
    public JIRAConfigurationException(String message)
    {
        this(message, null);
    }

    /**
     * @param message the detail message
     * @param cause the cause
     */
    public JIRAConfigurationException(String message, Throwable cause)
    {
        this(message, cause, null);
    }

    /**
     * @param message the detail message, for the logs
     * @param cause the cause, or {@code null}
     * @param translationKey the translation key of the message shown to the user, or {@code null} to show a generic
     *     one
     * @param translationParameters the parameters of the translation, or {@code null} if there's none
     */
    public JIRAConfigurationException(String message, Throwable cause, String translationKey,
        Object... translationParameters)
    {
        super(message, cause);
        this.translationKey = translationKey;
        this.translationParameters = translationParameters != null
            ? Collections.unmodifiableList(Arrays.asList(translationParameters)) : Collections.emptyList();
    }

    /**
     * @return the translation key of the message to show to the user, or {@code null} if there's none: the message
     *     of the exception is technical
     */
    public String getTranslationKey()
    {
        return this.translationKey;
    }

    /**
     * @return the parameters of the translation (see {@link #getTranslationKey()})
     */
    public List<Object> getTranslationParameters()
    {
        return this.translationParameters != null ? this.translationParameters : Collections.emptyList();
    }
}
