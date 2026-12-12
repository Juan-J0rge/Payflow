// Pipeline de CI do PayFlow (Declarative Pipeline).
//
// Requisitos no agente Jenkins:
//   - JDK 21 e Maven 3.9+ (ou o Maven Wrapper, se você gerá-lo com `mvn -N wrapper:wrapper`);
//   - Node.js 22;
//   - Docker (os testes de integração usam Testcontainers, e as imagens são construídas aqui).
//
// Publicação de imagens é OPCIONAL e só ocorre na branch main quando o parâmetro PUSH_IMAGES
// estiver marcado. Credencial esperada no Jenkins: 'registry-credentials' (usuário/senha) e a
// variável REGISTRY (ex.: ghcr.io/seu-usuario). Nada é publicado na AWS por este pipeline.

pipeline {
    agent any

    options {
        timestamps()
        timeout(time: 45, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '20'))
        disableConcurrentBuilds()
    }

    parameters {
        booleanParam(name: 'PUSH_IMAGES', defaultValue: false, description: 'Publicar imagens Docker no registry (apenas main)')
    }

    environment {
        SERVICES = 'auth-service account-service payment-service transaction-service notification-service'
        IMAGE_TAG = "${env.GIT_COMMIT ? env.GIT_COMMIT.take(8) : env.BUILD_NUMBER}"
        DOCKER_BUILDKIT = '1'
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Backend: testes unitários e de integração') {
            steps {
                // verify = compila + testes unitários (Surefire, *Test) + integração (Failsafe, *IT com Testcontainers).
                sh 'mvn -B -ntp -f backend/pom.xml verify'
            }
            post {
                always {
                    junit allowEmptyResults: true,
                          testResults: 'backend/**/target/surefire-reports/*.xml, backend/**/target/failsafe-reports/*.xml'
                }
            }
        }

        stage('Frontend: typecheck e build') {
            steps {
                dir('frontend') {
                    sh 'if [ -f package-lock.json ]; then npm ci; else npm install; fi'
                    sh 'npm run build'
                }
            }
        }

        stage('Imagens Docker') {
            steps {
                script {
                    env.SERVICES.split(' ').each { svc ->
                        sh "docker build --build-arg SERVICE=${svc} -t payflow/${svc}:${IMAGE_TAG} backend"
                    }
                    sh "docker build -t payflow/frontend:${IMAGE_TAG} frontend"
                }
            }
        }

        stage('Publicar imagens') {
            when {
                allOf {
                    branch 'main'
                    expression { params.PUSH_IMAGES }
                }
            }
            steps {
                withCredentials([usernamePassword(credentialsId: 'registry-credentials',
                                                  usernameVariable: 'REG_USER', passwordVariable: 'REG_PASS')]) {
                    sh 'echo "$REG_PASS" | docker login "$REGISTRY" -u "$REG_USER" --password-stdin'
                    script {
                        (env.SERVICES.split(' ') + ['frontend']).each { img ->
                            sh "docker tag payflow/${img}:${IMAGE_TAG} ${env.REGISTRY}/payflow-${img}:${IMAGE_TAG}"
                            sh "docker push ${env.REGISTRY}/payflow-${img}:${IMAGE_TAG}"
                        }
                    }
                }
            }
            post {
                always {
                    sh 'docker logout "$REGISTRY" || true'
                }
            }
        }
    }

    post {
        always {
            cleanWs(deleteDirs: true, notFailBuild: true)
        }
    }
}
