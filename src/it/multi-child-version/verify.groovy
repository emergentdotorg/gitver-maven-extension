String expectedVer = "1.2.3"
String apiVer = "4.5.6"

def baseDir = new File("$basedir")
def repoDir = new File("$localRepositoryPath")
String groupPath = "test/${baseDir.getName()}"

File repoPom = new File(repoDir, "${groupPath}/main/${expectedVer}/main-${expectedVer}.pom")
assert repoPom.isFile()
assert repoPom.text.contains("<version>${expectedVer}</version>")
assert !repoPom.text.contains('${revision}')

// A module with its own version still has its ${revision} parent version resolved
File apiRepoPom = new File(repoDir, "${groupPath}/api/${apiVer}/api-${apiVer}.pom")
assert apiRepoPom.isFile()
assert apiRepoPom.text.contains("<version>${expectedVer}</version>")
assert apiRepoPom.text.contains("<version>${apiVer}</version>")
assert !apiRepoPom.text.contains('${revision}')

return true
