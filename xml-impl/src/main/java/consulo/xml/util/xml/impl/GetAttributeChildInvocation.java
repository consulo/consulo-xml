package consulo.xml.util.xml.impl;

/**
 * @author peter
 */
public class GetAttributeChildInvocation implements Invocation {
  private final AttributeChildDescriptionImpl myDescription;

  public GetAttributeChildInvocation(AttributeChildDescriptionImpl description) {
    myDescription = description;
  }

  public Object invoke(DomInvocationHandler<?, ?> handler, Object[] args) throws Throwable {
    return handler.getAttributeChild(myDescription).getProxy();
  }
}
