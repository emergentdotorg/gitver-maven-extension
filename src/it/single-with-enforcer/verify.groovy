String expectedVer = "1.2.3"

def baseDir = new File("$basedir")
def repoDir = new File("$localRepositoryPath")
String groupPath = "test/${baseDir.getName()}"

File repoPom = new File(repoDir, "${groupPath}/main/${expectedVer}/main-${expectedVer}.pom")
assert repoPom.isFile()
assert repoPom.text.contains("<version>${expectedVer}</version>")

def buildLog = new File(baseDir, "build.log").text
assert buildLog.contains("enforcer:3.7.0:enforce (require-plugin-versions)")
assert !buildLog.contains("[WARNING] Gitver")

return true
