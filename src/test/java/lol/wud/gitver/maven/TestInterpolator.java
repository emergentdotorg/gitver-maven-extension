package lol.wud.gitver.maven;

import java.util.Optional;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.model.Model;
import org.apache.maven.model.building.DefaultModelBuildingRequest;
import org.apache.maven.model.building.ModelBuildingRequest;
import org.apache.maven.model.building.ModelProblemCollector;
import org.apache.maven.model.building.ModelProblemCollectorRequest;
import org.apache.maven.model.interpolation.DefaultModelVersionProcessor;
import org.apache.maven.model.interpolation.StringVisitorModelInterpolator;

@SuppressWarnings("deprecation")
final class TestInterpolator {

  private TestInterpolator() {}

  static Model interpolate(GitverSession session, Model raw) {
    MavenExecutionRequest request = session.request();
    ModelBuildingRequest req = new DefaultModelBuildingRequest();
    Optional.ofNullable(request.getUserProperties()).ifPresent(req::setUserProperties);
    Optional.ofNullable(request.getSystemProperties()).ifPresent(req::setSystemProperties);
    ModelProblemCollector ignoreProblems = (ModelProblemCollectorRequest problem) -> {};
    return new StringVisitorModelInterpolator()
        .setVersionPropertiesProcessor(new DefaultModelVersionProcessor())
        .interpolateModel(raw.clone(), raw.getProjectDirectory(), req, ignoreProblems);
  }
}
