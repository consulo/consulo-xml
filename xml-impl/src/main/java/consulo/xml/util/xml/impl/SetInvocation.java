package consulo.xml.util.xml.impl;

import consulo.xml.dom.Converter;
import consulo.xml.dom.SubTag;

/**
 * @author peter
 */
public class SetInvocation implements Invocation {
  private final Converter myConverter;

  protected SetInvocation(Converter converter) {
    myConverter = converter;
  }

  public Object invoke(DomInvocationHandler<?, ?> handler, Object[] args) throws Throwable {
    handler.assertValid();
    SubTag annotation = handler.getAnnotation(SubTag.class);
    Object arg = args[0];
    if (annotation != null && annotation.indicator() && arg instanceof Boolean) {
      if ((Boolean)arg) {
        handler.ensureTagExists();
      } else {
        handler.undefineInternal();
      }
    } else {
      String value = myConverter.toString(arg, new ConvertContextImpl(handler));
      if (value == null) {
        handler.undefineInternal();
      } else {
        handler.setValue(value);
      }
    }
    return null;
  }

}
