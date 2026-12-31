package odyssey;

import odyssey.net.Model;
import odyssey.shop.Looks;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

public final class Tidy implements AfterEachCallback {
    @Override
    public void afterEach(ExtensionContext context) {
        Model.reset();
        Looks.forget();
    }
}
