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
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.xwiki.contrib.jira.config.JIRAServer;
import org.xwiki.contrib.jira.macro.JIRAMacroParameters;
import org.xwiki.contrib.jira.macro.internal.source.JIRAServerResolver;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.block.WordBlock;
import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.macro.MacroContentParser;
import org.xwiki.rendering.syntax.Syntax;
import org.xwiki.rendering.transformation.MacroTransformationContext;
import org.xwiki.rendering.transformation.TransformationContext;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link JIRABlockAsyncRenderer}.
 *
 * @version $Id$
 */
@ComponentTest
class JIRABlockAsyncRendererTest
{
    @InjectMockComponents
    private JIRABlockAsyncRenderer renderer;

    @MockComponent
    private JIRAServerResolver jiraServerResolver;

    @MockComponent
    private MacroContentParser contentParser;

    @Test
    void executeWithTheSyntaxResolvedAtInitialization() throws Exception
    {
        MacroBlock macroBlock = new MacroBlock("jira", Map.of(), "", false);
        XDOM xdom = new XDOM(List.of(macroBlock));
        MacroTransformationContext context =
            new MacroTransformationContext(new TransformationContext(xdom, Syntax.XWIKI_2_1));
        context.setCurrentMacroBlock(macroBlock);
        JIRAMacroParameters parameters = new JIRAMacroParameters();
        when(this.jiraServerResolver.resolve(parameters)).thenReturn(new JIRAServer("http://localhost", "id"));
        // The syntax changes once the macro block is detached.
        when(this.contentParser.getCurrentSyntax(any())).thenReturn(Syntax.XWIKI_2_0, Syntax.XWIKI_2_1);
        Block result = new WordBlock("result");
        AsyncJIRAMacro macro = mock(AsyncJIRAMacro.class);
        when(macro.executeCodeMacro(same(parameters), any(),
            argThat(c -> Syntax.XWIKI_2_0.equals(c.getSyntax())))).thenReturn(List.of(result));

        this.renderer.initialize(macro, parameters, "", true, context);

        assertEquals(List.of(result), this.renderer.execute(true, false).getChildren().get(0).getChildren());
    }
}
