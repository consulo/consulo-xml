package consulo.xml.codeInspection.htmlInspections;

import com.dslplatform.json.CompiledJson;
import consulo.component.persist.PersistentStateComponent;
import consulo.localize.LocalizeValue;


/**
 * @author VISTALL
 * @since 11/03/2023
 */
@CompiledJson
public class HtmlUnknownTagInspectionState extends BaseHtmlEntitiesInspectionState<HtmlUnknownTagInspectionState>
  implements PersistentStateComponent<HtmlUnknownTagInspectionState> {
  private static final String[] ourDefaultValues = {"nobr", "noembed", "comment", "noscript", "embed", "script"};

  public HtmlUnknownTagInspectionState() {
    super(LocalizeValue.empty(), ourDefaultValues);
  }

  public HtmlUnknownTagInspectionState(LocalizeValue labelText) {
    super(labelText, ourDefaultValues);
  }
}
