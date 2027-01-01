FROM nginx:alpine
RUN mkdir -p /usr/share/nginx/html/actuator && \
    printf '{"status":"UP"}' > /usr/share/nginx/html/actuator/health && \
    printf '<meta name="viewport" content="width=device-width"><title>HelpDesk</title><main style="max-width:540px;margin:12vh auto;font:18px system-ui;color:#22304a"><h1>HelpDesk</h1><p>We are updating our account and ticket database. Please return shortly.</p></main>' > /usr/share/nginx/html/index.html && \
    cp /usr/share/nginx/html/index.html /usr/share/nginx/html/login
EXPOSE 80
