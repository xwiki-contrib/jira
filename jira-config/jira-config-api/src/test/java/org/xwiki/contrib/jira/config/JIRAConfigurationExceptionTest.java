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

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Unit tests for {@link JIRAConfigurationException}.
 *
 * @version $Id$
 */
class JIRAConfigurationExceptionTest
{
    @Test
    void messageAndCause()
    {
        Exception cause = new Exception("cause");

        JIRAConfigurationException exception = new JIRAConfigurationException("message", cause);
        assertEquals("message", exception.getMessage());
        assertSame(cause, exception.getCause());

        exception = new JIRAConfigurationException("message");
        assertEquals("message", exception.getMessage());
        assertNull(exception.getCause());
        assertNull(exception.getTranslationKey());
        assertEquals(List.of(), exception.getTranslationParameters());
    }

    @Test
    void translation()
    {
        JIRAConfigurationException exception =
            new JIRAConfigurationException("message", null, "translation.key", "first", 2);
        assertEquals("message", exception.getMessage());
        assertNull(exception.getCause());
        assertEquals("translation.key", exception.getTranslationKey());
        assertEquals(List.of("first", 2), exception.getTranslationParameters());
    }

    @Test
    void translationWithNullParameters()
    {
        JIRAConfigurationException exception =
            new JIRAConfigurationException("message", null, "translation.key", (Object[]) null);
        assertEquals("translation.key", exception.getTranslationKey());
        assertEquals(List.of(), exception.getTranslationParameters());
    }
}
