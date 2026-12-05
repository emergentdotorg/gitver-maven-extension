String expectedVer = "1.2.3"

def baseDir = new File("$basedir")
def repoDir = new File("$localRepositoryPath")
String groupPath = "test/${baseDir.getName()}"

File repoPom = new File(repoDir, "${groupPath}/main/${expectedVer}/main-${expectedVer}.pom")
assert repoPom.isFile()
String pom = repoPom.text
assert pom.contains("<version>${expectedVer}</version>" as CharSequence)
assert pom.contains("<unnamed.version>${expectedVer}</unnamed.version>" as CharSequence)
assert pom.contains("<named.version>${expectedVer}</named.version>" as CharSequence)
assert !pom.contains('${revision}')

return true
