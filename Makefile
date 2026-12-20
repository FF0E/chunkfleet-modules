# make builds our plugins, with their tests, and packs one zip per module into dist/, in place of the zips of an
# earlier build. Chunkfleet's base and the chunkfleet program that packs the zips come from the chunkfleet submodule.

MODULES = $(patsubst %/module.toml,%,$(wildcard modules/*/module.toml))
CRATES = $(patsubst %/Cargo.toml,%,$(wildcard modules/*/Cargo.toml))

.PHONY: all clean

# Without a daemon, the Gradle build leaves no Gradle process behind.
all: chunkfleet/go.mod
	./gradlew --no-daemon build
	for crate in $(CRATES); do (cd $$crate && cargo build --release --locked) || exit 1; done
	cd chunkfleet && CGO_ENABLED=0 go build -o $(CURDIR)/build/chunkfleet ./cmd/chunkfleet
	rm -rf dist
	build/chunkfleet pack -o dist $(MODULES)

# A clone without --recurse-submodules has an empty chunkfleet folder.
chunkfleet/go.mod:
	git submodule update --init

clean:
	rm -rf dist build modules/*/build plugins/*/build modules/*/target
