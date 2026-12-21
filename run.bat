@echo off
echo Starting Book Lending System...
echo App will be available at http://localhost:8082
echo H2 Console at http://localhost:8082/h2-console
echo.
call mvnw.cmd spring-boot:run
pause
