@echo off
echo Starting Book Lending System...
echo App will be available at http://localhost:8082
echo.
call mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev
pause
