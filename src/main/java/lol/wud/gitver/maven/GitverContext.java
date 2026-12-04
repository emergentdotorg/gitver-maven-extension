package lol.wud.gitver.maven;

import lol.wud.gitver.git.GitSituation;

record GitverContext(GitSituation gitSituation, RelatedProjects relatedProjects, ModelUpdater modelUpdater) {

    public static GitverContext from(
            GitSituation gitSituation, RelatedProjects relatedProjects, ModelUpdater modelUpdater) {
        return new GitverContext(gitSituation, relatedProjects, modelUpdater);
    }

    public static GitverContext from(
            GitSituation gitSituation, RelatedProjects relatedProjects, GitverSession session) {
        ModelUpdater modelUpdater = new ModelUpdater(session);
        return new GitverContext(gitSituation, relatedProjects, modelUpdater);
    }
}
