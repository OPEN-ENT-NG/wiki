#!/usr/bin/env groovy

pipeline {
  agent any

  environment {
    NPM_TOKEN = credentials('npm-token')
    TIPTAP_PRO_TOKEN = credentials('tiptap-pro-token')
  }

  stages {
    stage("Initialization") {
      steps {
        script {
          sh './build.sh init'
          def version = sh(returnStdout: true, script: 'docker run --rm -u `id -u`:`id -g` --env MAVEN_CONFIG=/var/maven/.m2 -w /usr/src/maven -v ./backend/:/usr/src/maven -v ~/.m2:/var/maven/.m2  opendigitaleducation/mvn-java8-node20:latest mvn -Duser.home=/var/maven help:evaluate -Dexpression=project.version -DforceStdout -q')
          buildName "${env.GIT_BRANCH.replace("origin/", "")}@${version}"
        }
      }
    }
    stage('Frontend') {
      steps {
        dir('frontend') {
          sh './build.sh clean init build'
        }
      }
    }

    stage('Backend') {
      steps {
        dir('backend') {
          sh 'mkdir -p ./src/main/resources/public/ || TRUE'
          sh 'find ./src/main/resources/public/ -maxdepth 1 -type f -exec rm -f {} +'
          sh 'cp -R ../frontend/dist/* ./src/main/resources/'
          sh 'rm -f ./src/main/resources/package.json'
          sh 'mv ./src/main/resources/*.html ./src/main/resources/view'
          sh './build.sh init clean build publish'
          sh 'rm -rf ../frontend/dist'
        }
      }
    }
    stage('Build image') {
      steps {
        sh './edifice image --archs=linux/amd64 --force --rebuild=false'
      }
    }

    stage('Publish Nexus') {
      when {
        expression {
          return env.DRY_RUN != 'true'
        }
      }
      steps {
        withCredentials([usernamePassword(credentialsId: 'nexus-npm-publish', usernameVariable: 'NEXUS_NPM_USR', passwordVariable: 'NEXUS_NPM_PSW')]) {
          configFileProvider([configFile(fileId: '.npmrc-infra-front-nexus', variable: 'NPMRC')]) {
            script {
              try {
                // The project .npmrc wins over --userconfig and routes @edifice.io to npmjs:
                // replace it for this stage only, then restore the tracked file
                sh 'cp $NPMRC frontend/.npmrc'
                // Nexus uses basic auth: NPM_TOKEN carries base64(user:password) for _auth;
                // set +x keeps it out of the log (Jenkins only masks the raw password)
                sh 'set +x; export NPM_TOKEN=$(printf "%s:%s" "$NEXUS_NPM_USR" "$NEXUS_NPM_PSW" | base64 | tr -d "\\n") && cd frontend && ./build.sh publishNexus'
              } finally {
                sh 'git checkout -- frontend/.npmrc'
              }
            }
          }
        }
      }
    }
  }

  post {
    cleanup {
      sh 'cd backend && (docker-compose down || true) && cd ../frontend && (docker-compose down || true)'
    }
  }
}
