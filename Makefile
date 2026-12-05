.PHONY: build test run serve benchmark docker-build docker-run

build:
	./mvnw -B clean verify

test:
	./mvnw -B test

run:
	./mvnw -B clean verify && java -jar target/bondsphere-0.1.0.jar eval

serve:
	java -jar target/bondsphere-0.1.0.jar serve

benchmark:
	java -jar target/bondsphere-0.1.0.jar benchmark --count 2000

docker-build:
	docker build -t bondsphere:0.1.0 .

docker-run:
	docker run --rm bondsphere:0.1.0
