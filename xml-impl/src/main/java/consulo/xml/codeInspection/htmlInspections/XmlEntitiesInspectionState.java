package consulo.xml.codeInspection.htmlInspections;

import com.dslplatform.json.CompiledJson;
import consulo.component.persist.PersistentStateComponent;
import consulo.localize.LocalizeValue;


/**
 * @author VISTALL
 * @since 11/03/2023
 */
@CompiledJson
public class XmlEntitiesInspectionState extends BaseXmlEntitiesInspectionState<XmlEntitiesInspectionState> implements PersistentStateComponent<XmlEntitiesInspectionState> {
  public XmlEntitiesInspectionState() {
  }

  public XmlEntitiesInspectionState(LocalizeValue labelText) {
    super(labelText);
  }

  public XmlEntitiesInspectionState(LocalizeValue labelText, String... defaultValues) {
    super(labelText, defaultValues);
  }
}
