$env:JAVA_HOME = "C:\Program Files\Java\jdk-26.0.1"
$mvn = "C:\Users\DELL\.m2\wrapper\dists\apache-maven-3.9.16\0daed3be3ebd1c706f0e69e8b07c6b73f5cc4ea3dfce72a8d0ec2e849ca2ddb0\bin\mvn.cmd"
Set-Location $PSScriptRoot
& $mvn -Plocal-h2 spring-boot:run "-Dspring-boot.run.profiles=local-h2"
