FROM --platform=linux/amd64 eclipse-temurin:17-jdk
ARG GRADLE=8.10.2
ARG CMDLINE=11076708
ENV ANDROID_HOME=/opt/android PATH=/opt/gradle/bin:/opt/android/cmdline-tools/latest/bin:$PATH
RUN apt-get update && apt-get install -y --no-install-recommends unzip curl && rm -rf /var/lib/apt/lists/* \
 && curl -fsSL https://services.gradle.org/distributions/gradle-$GRADLE-bin.zip -o /tmp/g.zip \
 && unzip -q /tmp/g.zip -d /opt && mv /opt/gradle-$GRADLE /opt/gradle \
 && mkdir -p $ANDROID_HOME/cmdline-tools \
 && curl -fsSL https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE}_latest.zip -o /tmp/c.zip \
 && unzip -q /tmp/c.zip -d $ANDROID_HOME/cmdline-tools && mv $ANDROID_HOME/cmdline-tools/cmdline-tools $ANDROID_HOME/cmdline-tools/latest \
 && rm /tmp/*.zip \
 && yes | sdkmanager --licenses >/dev/null \
 && sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0" "build-tools;34.0.0" >/dev/null
WORKDIR /src
