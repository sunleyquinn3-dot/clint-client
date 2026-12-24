# Clint Client 0.1.0 (Minecraft 1.21.11, Fabric)

Starter build: Right Shift opens and closes the menu. No modules yet.
Not compiled or tested yet.

## Build on GitHub
1. Create a new repository on github.com.
2. Unzip this project. Use "uploading an existing file" and drag in everything
   inside the clint-client folder.
3. Check that `.github/workflows/build.yml` is in the repository. If it is
   missing (hidden folders are sometimes skipped), choose Add file > Create new
   file, type that exact path as the name, and paste in the file's contents.
4. Open the Actions tab and wait for "Build Clint Client" to finish.
5. Open the run, download `clintclient-jar`, and unzip it.

## Install
Install Fabric Loader for 1.21.11. Put `clintclient-0.1.0.jar` (not a
`-sources` jar) and Fabric API for 1.21.11 in your `mods` folder.

If the build fails, copy the red error text from the Actions log.
