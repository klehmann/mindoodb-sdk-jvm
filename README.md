# MindooDB for Java servers and desktops

MindooDB is a database that people share: documents and files that are on the device, work without a connection, and sync with others
through a server that cannot read them. This package has all of it for desktops and servers with Java, with its own small library inside. No other
program has to run on the device, and no account with anybody is needed.

> **Not public yet.** This repository is private and version 0.0.5 is for trying it out. Names may still change.

MindooDB has the [Apache License 2.0](LICENSE): apps with it can be sold, and need not be open. `THIRD-PARTY.txt` has the licences of what is
built in, such as SQLCipher. Apps have to show these to people, usually on a page "Licences".

It has the same classes as the package for Android: what is written for one runs with the other.

## Add it to a program

Java 17 or later, Kotlin 2.3 with the plugin for `kotlinx.serialization`. macOS (Apple silicon and Intel), Windows (x64), and Linux (x64 and
arm64) with glibc 2.31 or later, such as Debian 11, Ubuntu 20.04 or RHEL 9; Alpine Linux has none. The repository is a Maven repository in the
directory `maven`. Clone it next to your program, or add it as a submodule:

```sh
git submodule add https://github.com/klehmann/mindoodb-sdk-jvm mindoodb
```

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { mavenCentral(); maven(uri("mindoodb/maven")) } }

// build.gradle.kts
plugins { kotlin("plugin.serialization") version "2.3.21" }
dependencies { implementation("de.mindoo:mindoodb-jvm:0.0.5") }
```

## First steps

```kotlin
import de.mindoo.mindoodb.*
import java.io.File
import kotlinx.serialization.Serializable

@Serializable data class Item(val title: String, val done: Boolean = false)

val directory = File("data/team")
val team = if (Tenant.exists(directory)) Tenant.open(directory, password)
    else Tenant.create(directory, "Our shopping", "Anna Smith/Acme", password)

val list = team["shopping"]
list.create(Item("Milk"))
list.observe<Item>(sortBy = listOf(Sort.ascending("title"))).collect { println(it.size) }   // now and after every change
```

**[The guide](GUIDE.md)** goes on from here: a list in Compose, a second person, sync, search, views, files, drafts.

## The example

`example` is a small notes app in Compose for the desktop: it makes a tenant, or joins one with an invitation, syncs, and approves other
devices of the same person.

```sh
cd example && ./gradlew run
```

With another directory it runs a second time, as another person: `./gradlew run --args="/tmp/ben/team"`.

## Good to know

- The data is in the directory you name, as SQLite with SQLCipher. The password protects the private keys, from which the keys of
  the databases come. [Where it is, the format, another password, backups](GUIDE.md#your-data-on-the-device).
- **On a server** each person whose data it works with has a directory and a `Tenant` object of their own, which all threads can use. There can be
  many at the same time. The keys of all open ones are in the memory of your process.
- The database runs inside of your process. Nothing else is started, and no port is opened unless you call `startDirect`.
- Everything is a suspending function or a `Flow` and does its work on other threads. For Java write a small class in Kotlin that wraps the
  calls you need in `runBlocking` or `future`.
- The jar has the libraries of all platforms, 65 MB together. At the start the one that is needed is written into the directory for
  temporary files, which must allow running it. If yours is mounted with `noexec`, set `-Djna.tmpdir` to another one.
- From Java 24 on, start the program with `--enable-native-access=ALL-UNNAMED`, or Java prints a warning.
