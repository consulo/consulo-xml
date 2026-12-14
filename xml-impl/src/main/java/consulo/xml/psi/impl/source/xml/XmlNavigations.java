package consulo.xml.psi.impl.source.xml;

import consulo.annotation.access.RequiredReadAction;
import consulo.application.concurrent.coroutine.ReadLock;
import consulo.navigation.Navigatable;
import consulo.navigation.NavigationRequest;
import consulo.navigation.NavigationResult;
import consulo.util.concurrent.coroutine.Coroutine;
import consulo.util.concurrent.coroutine.step.CallSubroutine;
import consulo.util.dataholder.Key;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/**
 * Navigation of a declaration which is shown at another element: the target is found under read lock, then its own
 * navigation runs as a part of this one.
 *
 * @author VISTALL
 * @since 2026-12-15
 */
final class XmlNavigations {
  private static final Key<Navigatable> TARGET = Key.create("xml.navigation.target");

  private XmlNavigations() {
  }

  static Coroutine<NavigationRequest, NavigationResult> readThenNavigate(@RequiredReadAction Supplier<@Nullable Navigatable> target) {
    return Coroutine.first(ReadLock.<NavigationRequest, NavigationRequest>apply((request, continuation) -> {
          continuation.putUserData(TARGET, target.get());
          return request;
        }))
        .then(CallSubroutine.call(continuation -> {
          Navigatable found = continuation.getUserData(TARGET);
          return found == null ? Navigatable.noNavigation() : found.navigateAsync();
        }));
  }
}
