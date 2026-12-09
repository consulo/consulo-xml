/*
 * Copyright 2000-2012 JetBrains s.r.o.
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
package consulo.xml.util.xml.ui;

import consulo.application.Application;
import consulo.language.editor.annotation.HighlightSeverity;
import consulo.project.Project;
import consulo.ui.ex.JBColor;
import consulo.ui.ex.awtUnsafe.TargetAWT;
import consulo.ui.image.Image;
import consulo.util.collection.ContainerUtil;
import consulo.util.lang.Pair;
import consulo.util.lang.StringUtil;
import consulo.xml.dom.*;
import consulo.xml.dom.editor.DomElementAnnotationsManager;
import consulo.xml.dom.editor.DomElementProblemDescriptor;
import consulo.xml.dom.editor.DomElementsProblemsHolder;
import org.jspecify.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ItemListener;
import java.util.*;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * @author peter
 */
public class ComboControl extends BaseModifiableControl<JComboBox<Pair<String, Image>>, String> {
  private static final Pair<String, Image> EMPTY = new ComboBoxItem(" ", null);
  private final Supplier<List<Pair<String, Image>>> myDataFactory;
  private boolean myNullable;
  private final Map<String, Image> myIcons = new HashMap<>();
  private final ItemListener myCommitListener = e -> {
    setModified();
    commit();
  };

  public ComboControl(GenericDomValue genericDomValue, Supplier<List<Pair<String, Image>>> dataFactory) {
    this(new DomStringWrapper(genericDomValue), dataFactory);
  }

  public ComboControl(DomWrapper<String> domWrapper, Supplier<List<Pair<String, Image>>> dataFactory) {
    super(domWrapper);
    myDataFactory = dataFactory;
    reset();
  }

  public ComboControl(DomWrapper<String> domWrapper, Class<? extends Enum> aClass) {
    super(domWrapper);
    myDataFactory = createEnumFactory(aClass);
    reset();
  }

  public final boolean isNullable() {
    return myNullable;
  }

  public final void setNullable(boolean nullable) {
    myNullable = nullable;
  }

  public ComboControl(GenericDomValue<?> reference) {
    this(reference, createResolvingFunction(reference));
  }

  public static Supplier<List<Pair<String, Image>>> createResolvingFunction(final GenericDomValue<?> reference) {
    return () -> {
      Converter converter = reference.getConverter();
      if (converter instanceof ResolvingConverter) {
        AbstractConvertContext context = new AbstractConvertContext() {
          public DomElement getInvocationElement() {
            return reference;
          }
        };
        ResolvingConverter<?> resolvingConverter = (ResolvingConverter) converter;
        Collection<?> variants = resolvingConverter.getVariants(context);
        List<Pair<String, Image>> all = ContainerUtil.map(
          variants,
          s -> Pair.create(ElementPresentationManager.getElementName(s), ElementPresentationManager.getIcon(s))
        );
        all.addAll(ContainerUtil.map(resolvingConverter.getAdditionalVariants(context), s -> Pair.<String, Image>create(s, null)));
        return all;
      }
      return Collections.emptyList();
    };
  }

  public static Supplier<List<Pair<String, Image>>> createPresentationFunction(Supplier<Collection<? extends Object>> variantFactory) {
    return () -> ContainerUtil.map(
      variantFactory.get(),
      s -> Pair.create(ElementPresentationManager.getElementName(s), ElementPresentationManager.getIcon(s))
    );
  }

  static Supplier<List<Pair<String, Image>>> createEnumFactory(Class<? extends Enum> aClass) {
    return () -> ContainerUtil.map2List(
      aClass.getEnumConstants(),
      s -> Pair.create(NamedEnumUtil.getEnumValueByElement(s), ElementPresentationManager.getIcon(s))
    );
  }

  public static <T extends Enum> JComboBox<Pair<String, Image>> createEnumComboBox(Class<T> type) {
    return tuneUpComboBox(new JComboBox<>(), createEnumFactory(type));
  }

  private static JComboBox<Pair<String, Image>> tuneUpComboBox(JComboBox<Pair<String, Image>> comboBox, Supplier<List<Pair<String, Image>>> dataFactory) {
    List<Pair<String, Image>> list = dataFactory.get();
    Set<String> standardValues = new HashSet<>();
    for (Pair<String, Image> pair : list) {
      comboBox.addItem(new ComboBoxItem(pair));
      standardValues.add(pair.first);
    }
    return initComboBox(comboBox, standardValues::contains);
  }

  private static class ComboBoxItem extends Pair<String, Image> {
    public ComboBoxItem(String first, Image second) {
      super(first, second);
    }

    public ComboBoxItem(Pair<String, Image> pair) {
      super(pair.first, pair.second);
    }

    @Override
    public String toString() {
      return StringUtil.notNullize(first);
    }
  }

  static JComboBox<Pair<String, Image>> initComboBox(JComboBox<Pair<String, Image>> comboBox, final Predicate<String> validity) {
    comboBox.setEditable(false);
    comboBox.setPrototypeDisplayValue(new ComboBoxItem("A", null));
    comboBox.setRenderer(new DefaultListCellRenderer() {
      @Override
      public Component getListCellRendererComponent(JList list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
        super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
        Pair<String, Image> pair = (Pair<String, Image>) value;
        String text = pair == null ? null : pair.first;
        setText(text);
        Dimension dimension = getPreferredSize();
        if (!validity.test(text)) {
          setFont(getFont().deriveFont(Font.ITALIC));
          setForeground(JBColor.RED);
        }
        setIcon(pair == null ? null : TargetAWT.to(pair.second));
        setPreferredSize(new Dimension(-1, dimension.height));
        return this;
      }
    });
    return comboBox;
  }

  @Override
  protected JComboBox<Pair<String, Image>> createMainComponent(JComboBox<Pair<String, Image>> boundedComponent) {
    return initComboBox(boundedComponent == null ? new JComboBox<>() : boundedComponent, this::isValidValue);
  }

  public boolean isValidValue(String object) {
    return myNullable && object == EMPTY.first || myIcons.containsKey(object);
  }

  private boolean dataChanged(List<Pair<String, Image>> newData) {
    JComboBox<Pair<String, Image>> comboBox = getComponent();
    int size = comboBox.getItemCount();
    List<Pair<String, Image>> oldData = new ArrayList<>(size);
    for (int i = 0; i < size; i++) {
      oldData.add(comboBox.getItemAt(i));
    }

    if (myNullable) {
      LinkedList<Pair<String, Image>> list = new LinkedList<>(newData);
      list.addFirst(EMPTY);
      newData = list;
    }

    return !newData.equals(oldData);
  }

  @Override
  protected boolean isCommitted() {
    return getComponent().isPopupVisible() || super.isCommitted();
  }

  @Override
  protected void doReset() {
    List<Pair<String, Image>> data = myDataFactory.get();
    JComboBox<Pair<String, Image>> comboBox = getComponent();
    comboBox.removeItemListener(myCommitListener);
    try {
      if (!dataChanged(data)) {
        super.doReset();
        return;
      }

      String oldValue = getValue();
      myIcons.clear();
      comboBox.removeAllItems();
      if (myNullable) {
        comboBox.addItem(EMPTY);
      }
      for (Pair<String, Image> s : data) {
        comboBox.addItem(new ComboBoxItem(s));
        myIcons.put(s.first, s.second);
      }
      setValue(oldValue);
      super.doReset();
    } finally {
      comboBox.addItemListener(myCommitListener);
    }
  }

  @Override
  public final @Nullable String getValue() {
    Pair<String, Image> pair = (Pair<String, Image>) getComponent().getSelectedItem();
    return pair == null || pair == EMPTY ? null : pair.first;
  }

  @Override
  public final void setValue(String value) {
    JComboBox<Pair<String, Image>> component = getComponent();
    if (!isValidValue(value)) {
      component.setEditable(true);
    }
    component.setSelectedItem(new ComboBoxItem(value, myIcons.get(value)));
    component.setEditable(false);
  }

  @Override
  protected void updateComponent() {
    DomElement domElement = getDomElement();
    if (domElement == null || !domElement.isValid()) return;

    JComboBox<Pair<String, Image>> comboBox = getComponent();

    Project project = getProject();
    Application.get().invokeLater(() -> {
      if (!project.isOpen()) return;
      if (!getDomWrapper().isValid()) return;

      DomElement currentElement = getDomElement();
      if (currentElement == null || !currentElement.isValid()) return;

      DomElementAnnotationsManager manager = DomElementAnnotationsManager.getInstance(project);
      DomElementsProblemsHolder holder = manager.getCachedProblemHolder(currentElement);
      List<DomElementProblemDescriptor> errorProblems = holder.getProblems(currentElement);
      List<DomElementProblemDescriptor> warningProblems = holder.getProblems(currentElement, true, HighlightSeverity.WARNING);

      Color background = getDefaultBackground();
      comboBox.setToolTipText(null);

      if (errorProblems.size() > 0) {
        background = getErrorBackground();
        comboBox.setToolTipText(TooltipUtils.getTooltipText(errorProblems));
      } else if (warningProblems.size() > 0) {
        background = getWarningBackground();
        comboBox.setToolTipText(TooltipUtils.getTooltipText(warningProblems));
      }

      Pair<String, Image> pair = (Pair<String, Image>) comboBox.getSelectedItem();
      String s = pair == null ? null : pair.first;
      background = s != null && s.trim().length() > 0 ? getDefaultBackground() : background;

      comboBox.setBackground(background);
      comboBox.getEditor().getEditorComponent().setBackground(background);
    });
  }
}
