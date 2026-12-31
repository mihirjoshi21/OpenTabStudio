/* Starts tuxguitar.sh, which is in Contents/Resources/app.
 * An application whose main program is a script cannot be signed as a whole,
 * and macOS may ask to install Rosetta to start it. */
#include <libgen.h>
#include <limits.h>
#include <mach-o/dyld.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>

int main(int argc, char **argv) {
	char path[PATH_MAX], real[PATH_MAX], script[PATH_MAX];
	uint32_t size = sizeof(path);
	(void) argc;
	if (_NSGetExecutablePath(path, &size) != 0 || realpath(path, real) == NULL) {
		return 1;
	}
	if (snprintf(script, sizeof(script), "%s/../Resources/app/tuxguitar.sh", dirname(real)) >= (int) sizeof(script)) {
		return 1;
	}
	argv[0] = script;
	execv(script, argv);
	perror(script);
	return 1;
}
