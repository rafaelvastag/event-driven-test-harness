package br.com.exemplo.cucumber;

import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectPackages;
import org.junit.platform.suite.api.Suite;

/**
 * Ponto de entrada: `mvn test` executa todos os .feature de src/test/resources/features.
 *
 * Para escolher cenários por tag:
 *   mvn test -Dcucumber.filter.tags="@api-externa"
 *   mvn test -Dcucumber.filter.tags="@smoke and not @lento"
 */
@Suite
@IncludeEngines("cucumber")
@SelectPackages("features")
public class RunCucumberTest {
}
