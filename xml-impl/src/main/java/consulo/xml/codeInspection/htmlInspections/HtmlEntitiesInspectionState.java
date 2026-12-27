package consulo.xml.codeInspection.htmlInspections;

import com.dslplatform.json.CompiledJson;
import consulo.component.persist.PersistentStateComponent;
import consulo.localize.LocalizeValue;


/**
 * @author VISTALL
 * @since 11/03/2023
 */
@CompiledJson
public class HtmlEntitiesInspectionState extends BaseHtmlEntitiesInspectionState<HtmlEntitiesInspectionState>
  implements PersistentStateComponent<HtmlEntitiesInspectionState> {
  public HtmlEntitiesInspectionState() {
  }

  public HtmlEntitiesInspectionState(LocalizeValue labelText) {
    super(labelText);
  }

  public HtmlEntitiesInspectionState(LocalizeValue labelText, String... defaultValues) {
    super(labelText, defaultValues);
  }
}
