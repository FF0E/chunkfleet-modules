# make builds our plugins, with their tests, and packs one zip per blueprint into dist/. Chunkfleet's base and the
# chunkfleet program that packs the zips come from the chunkfleet submodule.

BLUEPRINTS = $(patsubst %/blueprint.toml,%,$(wildcard blueprints/*/blueprint.toml))
CRATES = $(patsubst %/Cargo.toml,%,$(wildcard blueprints/*/Cargo.toml))

.PHONY: all clean

# Without a daemon, the Gradle build leaves no Gradle process behind.
all: chunkfleet/go.mod
	./gradlew --no-daemon build
	for crate in $(CRATES); do (cd $$crate && cargo build --release --locked) || exit 1; done
	cd chunkfleet && CGO_ENABLED=0 go build -o $(CURDIR)/build/chunkfleet ./cmd/chunkfleet
	build/chunkfleet pack -o dist $(BLUEPRINTS)

# A clone without --recurse-submodules has an empty chunkfleet folder.
chunkfleet/go.mod:
	git submodule update --init

clean:
	rm -rf dist build blueprints/*/build plugins/*/build blueprints/*/target
