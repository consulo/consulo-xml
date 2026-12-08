/*
 * Copyright 2000-2013 JetBrains s.r.o.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.intellij.xml.config;

import consulo.application.AllIcons;
import consulo.language.icon.IconDescriptorUpdaters;
import consulo.language.psi.PsiFile;
import consulo.module.Module;
import consulo.ui.ex.SimpleTextAttributes;
import consulo.ui.ex.awt.speedSearch.TreeSpeedSearch;
import consulo.ui.ex.awt.tree.ColoredTreeCellRenderer;
import consulo.ui.image.Image;
import consulo.util.collection.MultiMap;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFilePresentation;
import consulo.virtualFileSystem.archive.ArchiveFileSystem;
import consulo.virtualFileSystem.fileType.FileType;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.util.*;

public class ConfigFilesTreeBuilder {
    private final JTree myTree;

    public ConfigFilesTreeBuilder(JTree tree) {
        myTree = tree;
        installSearch(tree);
    }

    public Set<PsiFile> buildTree(DefaultMutableTreeNode root, ConfigFileSearcher... searchers) {
        Set<PsiFile> psiFiles = new HashSet<>();
        MultiMap<Module, PsiFile> files = new MultiMap<>();
        MultiMap<VirtualFile, PsiFile> jars = new MultiMap<>();
        MultiMap<VirtualFile, PsiFile> virtualFiles = new MultiMap<>();

        for (ConfigFileSearcher searcher : searchers) {
            files.putAllValues(searcher.getFilesByModules());
            jars.putAllValues(searcher.getJars());
            virtualFiles.putAllValues(searcher.getVirtualFiles());
        }

        psiFiles.addAll(buildModuleNodes(files, jars, root));

        for (Map.Entry<VirtualFile, Collection<PsiFile>> entry : virtualFiles.entrySet()) {
            DefaultMutableTreeNode node = createFileNode(entry.getKey());
            List<PsiFile> list = new ArrayList<>(entry.getValue());
            Collections.sort(list, FILE_COMPARATOR);
            for (PsiFile file : list) {
                node.add(createFileNode(file));
            }
            root.add(node);
        }

        return psiFiles;
    }

    public DefaultMutableTreeNode addFile(VirtualFile file) {
        DefaultMutableTreeNode root = (DefaultMutableTreeNode)myTree.getModel().getRoot();
        DefaultMutableTreeNode treeNode = createFileNode(file);
        root.add(treeNode);
        DefaultTreeModel model = (DefaultTreeModel)myTree.getModel();
        model.nodeStructureChanged(root);

        return treeNode;
    }

    public Set<PsiFile> buildModuleNodes(
        MultiMap<Module, PsiFile> files,
        MultiMap<VirtualFile, PsiFile> jars,
        DefaultMutableTreeNode root
    ) {

        HashSet<PsiFile> psiFiles = new HashSet<PsiFile>();
        List<Module> modules = new ArrayList<consulo.module.Module>(files.keySet());
        Collections.sort(modules, new Comparator<Module>() {
            public int compare(consulo.module.Module o1, Module o2) {
                return o1.getName().compareTo(o2.getName());
            }
        });
        for (Module module : modules) {
            DefaultMutableTreeNode moduleNode = createFileNode(module);
            root.add(moduleNode);
            if (files.containsKey(module)) {
                List<PsiFile> moduleFiles = new ArrayList<>(files.get(module));

                MultiMap<FileType, PsiFile> filesByType = new MultiMap<>();
                for (PsiFile file : moduleFiles) {
                    filesByType.putValue(file.getFileType(), file);
                }
                if (hasNonEmptyGroups(filesByType)) {
                    for (Map.Entry<FileType, Collection<PsiFile>> entry : filesByType.entrySet()) {
                        DefaultMutableTreeNode fileTypeNode = createFileNode(entry.getKey());
                        moduleNode.add(fileTypeNode);
                        addChildrenFiles(psiFiles, fileTypeNode, new ArrayList<>(entry.getValue()));
                    }
                }
                else {
                    addChildrenFiles(psiFiles, moduleNode, moduleFiles);
                }
            }
        }
        for (VirtualFile file : jars.keySet()) {
            List<PsiFile> list = new ArrayList<>(jars.get(file));
            PsiFile jar = list.get(0).getManager().findFile(file);
            if (jar != null) {
                DefaultMutableTreeNode jarNode = createFileNode(jar);
                root.add(jarNode);
                Collections.sort(list, FILE_COMPARATOR);
                for (PsiFile psiFile : list) {
                    jarNode.add(createFileNode(psiFile));
                    psiFiles.add(psiFile);
                }
            }
        }
        return psiFiles;
    }

    private static String getFileTypeNodeName(FileType fileType) {
        return fileType.getDisplayName() + " context files";
    }

    private boolean hasNonEmptyGroups(MultiMap<FileType, PsiFile> filesByType) {
        byte nonEmptyGroups = 0;
        for (Map.Entry<FileType, Collection<PsiFile>> entry : filesByType.entrySet()) {
            Collection<PsiFile> files = entry.getValue();
          if (files != null && files.size() > 0) {
            nonEmptyGroups++;
          }
        }
        return nonEmptyGroups > 1;
    }

    private void addChildrenFiles(Set<PsiFile> psiFiles, DefaultMutableTreeNode parentNode, List<PsiFile> moduleFiles) {
        Collections.sort(moduleFiles, FILE_COMPARATOR);
        for (PsiFile file : moduleFiles) {
            DefaultMutableTreeNode fileNode = createFileNode(file);
            parentNode.add(fileNode);
            psiFiles.add(file);
        }
    }

    protected DefaultMutableTreeNode createFileNode(Object file) {
        return new DefaultMutableTreeNode(file);
    }

    private static final Comparator<PsiFile> FILE_COMPARATOR = (o1, o2) -> o1.getName().compareTo(o2.getName());

    public static void renderNode(Object value, boolean expanded, ColoredTreeCellRenderer renderer) {
      if (!(value instanceof DefaultMutableTreeNode)) {
        return;
      }
        Object object = ((DefaultMutableTreeNode)value).getUserObject();
        if (object instanceof FileType) {
            FileType fileType = (FileType)object;
            renderer.setIcon(fileType.getIcon());
            renderer.append(getFileTypeNodeName(fileType), SimpleTextAttributes.REGULAR_ATTRIBUTES);
        }
        else if (object instanceof consulo.module.Module) {
            consulo.module.Module module = (consulo.module.Module)object;
            renderer.setIcon(AllIcons.Nodes.Module);
            String moduleName = module.getName();
            renderer.append(moduleName, SimpleTextAttributes.REGULAR_ATTRIBUTES);
        }
        else if (object instanceof PsiFile) {
            PsiFile psiFile = (PsiFile)object;
            Image icon = IconDescriptorUpdaters.getIcon(psiFile, 0);
            renderer.setIcon(icon);
            String fileName = psiFile.getName();
            renderer.append(fileName, SimpleTextAttributes.REGULAR_ATTRIBUTES);
            VirtualFile virtualFile = psiFile.getVirtualFile();
            if (virtualFile != null) {
                String path = virtualFile.getPath();
                int i = path.indexOf(ArchiveFileSystem.ARCHIVE_SEPARATOR);
                if (i >= 0) {
                    path = path.substring(i + ArchiveFileSystem.ARCHIVE_SEPARATOR.length());
                }
                renderer.append(" (" + path + ")", SimpleTextAttributes.GRAYED_ATTRIBUTES);
            }
        }
        else if (object instanceof VirtualFile) {
            VirtualFile file = (VirtualFile)object;
            renderer.setIcon(VirtualFilePresentation.getIcon(file));
            renderer.append(file.getName(), SimpleTextAttributes.REGULAR_ATTRIBUTES);
            String path = file.getPath();
            int i = path.indexOf(ArchiveFileSystem.ARCHIVE_SEPARATOR);
            if (i >= 0) {
                path = path.substring(i + ArchiveFileSystem.ARCHIVE_SEPARATOR.length());
            }
            renderer.append(" (" + path + ")", SimpleTextAttributes.GRAYED_ATTRIBUTES);
        }
    }

    public static void installSearch(JTree tree) {
        new TreeSpeedSearch(tree, treePath -> {
            Object object = ((DefaultMutableTreeNode)treePath.getLastPathComponent()).getUserObject();
            if (object instanceof Module) {
                return ((Module)object).getName();
            }
            else if (object instanceof PsiFile) {
                return ((PsiFile)object).getName();
            }
            else if (object instanceof VirtualFile) {
                return ((VirtualFile)object).getName();
            }
            else {
                return "";
            }
        });
    }
}
