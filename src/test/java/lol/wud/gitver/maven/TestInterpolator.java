package lol.wud.gitver.maven;

import java.util.Optional;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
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

  static Model interpolate(MavenSession session, Model raw) {
    return interpolate(session.getRequest(), raw);
  }

  static Model interpolate(MavenExecutionRequest request, Model raw) {
    ModelBuildingRequest req = new DefaultModelBuildingRequest();
    Optional.ofNullable(request.getUserProperties()).ifPresent(req::setUserProperties);
    Optional.ofNullable(request.getSystemProperties()).ifPresent(req::setSystemProperties);
    ModelProblemCollector ignoreProblems = (ModelProblemCollectorRequest problem) -> {};
    return new StringVisitorModelInterpolator()
        .setVersionPropertiesProcessor(new DefaultModelVersionProcessor())
        .interpolateModel(raw.clone(), raw.getProjectDirectory(), req, ignoreProblems);
  }
}
