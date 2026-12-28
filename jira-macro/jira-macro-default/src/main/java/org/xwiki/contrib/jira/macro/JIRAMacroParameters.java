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

import java.util.List;
import java.util.Properties;

import org.xwiki.properties.annotation.PropertyAdvanced;
import org.xwiki.properties.annotation.PropertyDescription;
import org.xwiki.properties.annotation.PropertyDisplayType;
import org.xwiki.rendering.block.Block;
import org.xwiki.stability.Unstable;

/**
 * Parameters for the {@link org.xwiki.contrib.jira.macro.internal.JIRAMacro} Macro.
 *
 * @version $Id$
 * @since 4.2M1
 */
public class JIRAMacroParameters extends AbstractJIRAMacroParameters
{
    /**
     * @see #getSource()
     */
    private String source = "list";

    /**
     * @see #getStyle()
     */
    private String style = "table";

    /**
     * @see #getFields()
     */
    private JIRAFields fields = new JIRAFields();

    /**
     * @see #getFieldNames()
     */
    private List<String> fieldNames;

    private Properties extraParameters = new Properties();

    private int maxCount = -1;

    /**
     * @see #getEmptyMessage()
     */
    private String emptyMessage;

    /**
     * @param source see {@link #getSource()}
     */
    @PropertyDescription("how JIRA issues are defined (e.g. \"jql\", \"list\")")
    public void setSource(String source)
    {
        this.source = source;
    }

    /**
     * @return the hint of the data source to use to fetch JIRA issues
     */
    public String getSource()
    {
        return this.source;
    }

    /**
     * @param style see {@link #getStyle()}
     */
    @PropertyDescription("how JIRA issues are displayed (e.g. \"table\", \"list\", \"enum\")")
    public void setStyle(String style)
    {
        this.style = style;
    }

    /**
     * @return the hint of the Displayer to use to display JIRA issues
     */
    public String getStyle()
    {
        return this.style;
    }

    /**
     * @param fields see {@link #getFields()}
     */
    @PropertyDescription("the fields to be displayed with optional labels and types (default field list depends "
        + "on the style used). Format is id1:label1!type1,id2:label2!type2")
    public void setFields(JIRAFields fields)
    {
        this.fields = fields;
    }

    /**
     * @return the list of JIRA fields to display along with optional labels and types (if not defined, a default list
     *         of fields defined by the chosen Displayer will be used).
     *         String format is {@code id1:label1!type1,id2:label2!type2}
     */
    public JIRAFields getFields()
    {
        return this.fields;
    }

    /**
     * @param fieldNames see {@link #getFieldNames()}
     * @deprecated use {@link #setFields(JIRAFields)} using the format {@code id:label!type}
     */
    @PropertyDescription("the pretty names of the fields in the order in which they are displayed")
    @Deprecated(since = "8.3")
    public void setFieldNames(List<String> fieldNames)
    {
        this.fieldNames = fieldNames;
    }

    /**
     * @return the names to use for JIRA issue fields for Displayers displaying the field names (eg the Table
     *         Data Source)
     * @deprecated use {@link #setFields(JIRAFields)} using the format {@code id:label!type}
     */
    @Deprecated(since = "8.3")
    public List<String> getFieldNames()
    {
        return this.fieldNames;
    }

    /**
     * @param extraParameters see {@link #getParameters()}
     */
    @PropertyDescription("extra parameters for sources, displayers and field displayers")
    public void setParameters(Properties extraParameters)
    {
        this.extraParameters = extraParameters;
    }

    /**
     * @return the list of extra configuration parameters that can be used by sources, displayers and field displayers
     */
    public Properties getParameters()
    {
        return this.extraParameters;
    }

    /**
     * @param maxCount see {@link #getMaxCount()}
     */
    @PropertyDescription("the max number of JIRA issues to display")
    public void setMaxCount(int maxCount)
    {
        this.maxCount = maxCount;
    }

    /**
     * @return the maximum number of JIRA issues to display (if not specified defaults to the value configured in your
     *         JIRA instance)
     */
    public int getMaxCount()
    {
        return this.maxCount;
    }

    /**
     * @param emptyMessage see {@link #getEmptyMessage()}
     * @since 11.2.0
     */
    @Unstable
    @PropertyAdvanced
    @PropertyDisplayType({ List.class, Block.class })
    @PropertyDescription("the message to display when no issues are found. Wiki syntax is supported. "
        + "When left empty, no message is displayed.")
    public void setEmptyMessage(String emptyMessage)
    {
        this.emptyMessage = emptyMessage;
    }

    /**
     * @return the message to display instead of the JIRA issues when none are found, written in the syntax of the
     *         content in which the macro is used. When it's blank, the Displayer is called even if there are no issues
     * @since 11.2.0
     */
    @Unstable
    public String getEmptyMessage()
    {
        return this.emptyMessage;
    }
}
