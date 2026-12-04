/*
 * Copyright (C) 2026 European Union
 *
 * Licensed under the EUPL, Version 1.2 or - as soon they will be approved by the European Commission - subsequent
 * versions of the EUPL (the "Licence"); You may not use this work except in compliance with the Licence.
 *
 * You may obtain a copy of the Licence at:
 *
 * https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the Licence is distributed on an
 * "AS IS" basis, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the Licence for
 * the specific language governing permissions and limitations under the Licence.
 */

package com.gitb.tbs;

import com.gitb.engine.TestEngineConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class Application {

    public static void main(String[] args) {
        // Keep all temporary files under the engine's temp location (never the OS temp folder) - this must come first.
        var tempRoot = TestEngineConfiguration.configureTempFolders();
        // Embedded Tomcat's working folder and the folder for the parts of incoming multipart requests.
        System.setProperty("server.tomcat.basedir", TestEngineConfiguration.prepareTempFolder(tempRoot, "tomcat", true).toString());
        System.setProperty("spring.servlet.multipart.location", TestEngineConfiguration.prepareTempFolder(tempRoot, "uploads", true).toString());
        SpringApplication.run(Application.class, args);
    }

}
