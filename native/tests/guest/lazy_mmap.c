// Regression test for lazy MAP_NORESERVE mappings: Refract Native commits their pages on
// first touch, like Linux, instead of charging the whole reservation to Windows' commit limit.
// Unreal Engine 5's FMallocBinned3 reserves all its pools as one 48 GiB MAP_NORESERVE block.
#include <errno.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>

#define GIB (1024ull * 1024 * 1024)
#define PAGE 4096ull

int main(void) {
    const size_t size = 48 * GIB;
    char* p = mmap(NULL, size, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS | MAP_NORESERVE, -1, 0);
    if (p == MAP_FAILED) {
        printf("mmap(48 GiB, MAP_NORESERVE) failed: errno=%d (%s)\n", errno, strerror(errno));
        return 1;
    }
    printf("mmap(48 GiB, MAP_NORESERVE) = %p\n", (void*)p);

    // Pages far apart: the start, the middle and the end of the reservation.
    const size_t offs[] = {0, PAGE, (size / 2) & ~(PAGE - 1), size - PAGE};
    for (size_t i = 0; i < sizeof(offs) / sizeof(offs[0]); ++i) {
        p[offs[i]] = (char)(i + 1);
        if (p[offs[i]] != (char)(i + 1)) {
            printf("readback failed at 0x%zx\n", offs[i]);
            return 1;
        }
    }
    printf("first touch and readback ok\n");

    // mprotect over the whole lazy reservation must succeed without committing all of it.
    if (mprotect(p, size, PROT_READ | PROT_WRITE) != 0) {
        printf("mprotect(whole reservation) failed: errno=%d\n", errno);
        return 1;
    }
    // Protection changes apply to already-committed pages of a lazy mapping too.
    if (mprotect(p + PAGE, PAGE, PROT_READ) != 0) {
        printf("mprotect(page, PROT_READ) failed: errno=%d\n", errno);
        return 1;
    }
    if (p[PAGE] != 2) {
        printf("read after mprotect(PROT_READ) failed\n");
        return 1;
    }
    if (mprotect(p, size, PROT_READ | PROT_WRITE) != 0 || (p[PAGE] = 9) != 9) {
        printf("write after restoring PROT_WRITE failed\n");
        return 1;
    }
    printf("mprotect ok\n");

    // MADV_DONTNEED releases the pages again; a later read faults in a zeroed page.
    if (madvise(p, PAGE, MADV_DONTNEED) != 0) {
        printf("madvise(MADV_DONTNEED) failed: errno=%d\n", errno);
        return 1;
    }
    if (p[0] != 0) {
        printf("page was not cleared by MADV_DONTNEED: %d\n", p[0]);
        return 1;
    }
    p[0] = 7;
    if (p[0] != 7) {
        printf("touch after MADV_DONTNEED failed\n");
        return 1;
    }
    printf("madvise(MADV_DONTNEED) ok\n");

    if (munmap(p, size) != 0) {
        printf("munmap failed: errno=%d\n", errno);
        return 1;
    }
    printf("lazy mmap ok\n");
    return 0;
}
