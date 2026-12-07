call mvn clean package -Dmaven.test.skip=true

cd target
rename moqrelay-openfire-plugin-assembly.jar moqrelay.jar
rd "D:\Openfire\openfire_5_0_4\plugins\moqrelay" /q /s
del "D:\Openfire\openfire_5_0_4\plugins\moqrelay.jar" 
del /q "D:\Openfire\openfire_5_0_4\logs\*.*"
copy moqrelay.jar D:\Openfire\openfire_5_0_4\plugins\moqrelay.jar

pause