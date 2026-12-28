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

import org.junit.jupiter.api.Test;
import org.xwiki.bridge.DocumentAccessBridge;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.contrib.jira.macro.JIRAMacroParameters;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.rendering.async.internal.block.BlockAsyncRendererExecutor;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.WordBlock;
import org.xwiki.rendering.transformation.MacroTransformationContext;
import org.xwiki.test.annotation.BeforeComponent;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.mockito.MockitoComponentManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AsyncJIRAMacro}.
 *
 * @version $Id$
 */
@ComponentTest
class AsyncJIRAMacroTest
{
    @InjectMockComponents
    private AsyncJIRAMacro macro;

    @MockComponent
    private JIRABlockAsyncRenderer renderer;

    @MockComponent
    private BlockAsyncRendererExecutor executor;

    @MockComponent
    private DocumentAccessBridge documentAccessBridge;

    @BeforeComponent
    void registerContextComponentManager(MockitoComponentManager componentManager) throws Exception
    {
        componentManager.registerComponent(ComponentManager.class, "context", componentManager);
    }

    @Test
    void executeWithTheRightsOfTheAuthor() throws Exception
    {
        DocumentReference source = new DocumentReference("wiki", "Space", "Page");
        DocumentReference author = new DocumentReference("wiki", "XWiki", "Author");
        when(this.renderer.getSourceReference()).thenReturn(source);
        when(this.documentAccessBridge.getCurrentAuthorReference()).thenReturn(author);
        Block result = new WordBlock("result");
        when(this.executor.execute(same(this.renderer), argThat(configuration ->
            source.equals(configuration.getSecureDocumentReference())
                && author.equals(configuration.getSecureAuthorReference())))).thenReturn(result);

        assertEquals(List.of(result),
            this.macro.execute(new JIRAMacroParameters(), "", new MacroTransformationContext()));
    }
}
