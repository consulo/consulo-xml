// Copyright 2000-2018 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license that can be found in the LICENSE file.

package consulo.xml.util.xml.structure;

import consulo.codeEditor.Editor;
import consulo.fileEditor.structureView.StructureViewModel;
import consulo.fileEditor.structureView.TreeBasedStructureViewBuilder;
import consulo.xml.language.psi.XmlFile;
import consulo.xml.dom.DomElement;
import consulo.xml.dom.DomService;

import org.jspecify.annotations.Nullable;
import java.util.function.Function;

public class DomStructureViewBuilder extends TreeBasedStructureViewBuilder
{
	private final Function<DomElement, DomService.StructureViewMode> myDescriptor;
	private final XmlFile myFile;

	public DomStructureViewBuilder(final XmlFile file, final Function<DomElement, DomService.StructureViewMode> descriptor)
	{
		myFile = file;
		myDescriptor = descriptor;
	}

	@Override
	public StructureViewModel createStructureViewModel(@Nullable Editor editor)
	{
		return new DomStructureViewTreeModel(myFile, myDescriptor, editor);
	}
}
