@ApplicationModule(
        displayName = "Source",
        allowedDependencies = {"shared", "auth::api", "client::api", "sse::api"}
)
package org.github.engine.source;

import org.springframework.modulith.ApplicationModule;
