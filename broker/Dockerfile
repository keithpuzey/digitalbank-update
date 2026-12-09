# ActiveMQ Artemis

FROM eclipse-temurin:17-jdk-jammy
LABEL maintainer="Apache ActiveMQ Team"
# Make sure pipes are considered to determine success, see: https://github.com/hadolint/hadolint/wiki/DL4006
SHELL ["/bin/bash", "-o", "pipefail", "-c"]
WORKDIR /opt

ARG ARTEMIS_VERSION=2.57.0

ENV ARTEMIS_USER artemis
ENV ARTEMIS_PASSWORD artemis
ENV ANONYMOUS_LOGIN false
ENV CREATE_ARGUMENTS --user ${ARTEMIS_USER} --password ${ARTEMIS_PASSWORD} --silent --http-host 0.0.0.0 --relax-jolokia

# Patch OS packages, install dependencies, add user and group for artemis
RUN apt-get update \
    && apt-get upgrade -y \
    && apt-get install -y --no-install-recommends libaio1 wget \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd -g 1000 -r artemis \
    && useradd -r -u 1000 -g artemis artemis

# Download Apache Artemis
RUN wget -q -O amq.tar.gz https://archive.apache.org/dist/artemis/artemis/${ARTEMIS_VERSION}/apache-artemis-${ARTEMIS_VERSION}-bin.tar.gz \
    && tar -xf amq.tar.gz \
    && mv apache-artemis-${ARTEMIS_VERSION} activemq-artemis \
    && rm amq.tar.gz

# Web Server
EXPOSE 8161 \
# JMX Exporter
    9404 \
# Port for CORE,MQTT,AMQP,HORNETQ,STOMP,OPENWIRE
    61616 \
# Port for HORNETQ,STOMP
    5445 \
# Port for AMQP
    5672 \
# Port for MQTT
    1883 \
#Port for STOMP
    61613

RUN mkdir /var/lib/artemis-instance && chown -R artemis:artemis /var/lib/artemis-instance

COPY docker-run.sh /

USER artemis

# Expose some outstanding folders
VOLUME ["/var/lib/artemis-instance"]
WORKDIR /var/lib/artemis-instance

ENTRYPOINT ["/docker-run.sh"]
CMD ["run"]