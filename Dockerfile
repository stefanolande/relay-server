FROM eclipse-temurin:17-jre
COPY target/scala-3.3.4/radioware-relay-server.jar /radioware-relay-server.jar
# The status page lists listener IPs: publish 8080 only on localhost or behind auth.
ENV WEB_URL=0.0.0.0
EXPOSE 64123/udp 40000/udp 8080/tcp
USER 65534:65534
ENTRYPOINT ["java", "-jar", "/radioware-relay-server.jar"]
