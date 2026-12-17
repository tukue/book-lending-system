#!/bin/bash
echo "Starting Book Lending System..."
echo "App: http://localhost:8082"
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
